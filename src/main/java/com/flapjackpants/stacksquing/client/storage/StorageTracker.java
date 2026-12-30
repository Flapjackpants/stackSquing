package com.flapjackpants.stacksquing.client.storage;

import com.flapjackpants.stacksquing.client.ItemNames;
import com.flapjackpants.stacksquing.client.StackSquingClient;
import com.flapjackpants.stacksquing.core.CommandProcessor;
import com.flapjackpants.stacksquing.core.StorageMemory;
import com.flapjackpants.stacksquing.core.StorageMemory.Container;
import com.flapjackpants.stacksquing.core.StorageMemory.Spot;
import fi.dy.masa.malilib.event.RenderEventHandler;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps {@link StorageMemory} up to date and works out what to highlight. Containers are read when they are closed;
 * in singleplayer the loaded ones are also read straight from the server. Everything here runs on the client thread
 * except the body of {@link #scan}.
 */
public final class StorageTracker {
    private static final Logger LOGGER = LoggerFactory.getLogger("stacksquing");
    private static final int SCAN_TICKS = 20;
    private static final int SAVE_TICKS = 600;
    /** How long after a click a screen may still open for that block. */
    private static final int OPEN_TICKS = 60;

    private static ClientPacketListener connection;
    private static Level level;
    private static StorageMemory memory;
    private static Path file;
    private static boolean unsaved;
    private static int ticks;

    private static BlockPos clicked;
    private static int clickedAt;
    private static Open open;
    /** Contents read from closed screens so far; a scan that started before the latest one is out of date. */
    private static int closes;
    private static boolean scanning;

    private static Map<String, Integer> needed = Map.of();
    private static Set<String> neededIds = Set.of();
    private static List<BlockPos> highlighted = List.of();
    private static Set<Slot> wantedSlots = Set.of();

    private StorageTracker() {
    }

    /** The storage screen being looked at. */
    private static final class Open {
        final AbstractContainerMenu menu;
        final String dimension;
        /** Null when the screen does not belong to a known block. */
        Spot spot;
        Spot otherHalf;
        boolean enderChest;
        boolean filled;
        AutoTake autoTake;
        final Set<String> pinned = new HashSet<>();

        Open(AbstractContainerMenu menu, Level level) {
            this.menu = menu;
            this.dimension = id(level);
            BlockPos pos = clicked;
            clicked = null;
            if (pos == null || ticks - clickedAt > OPEN_TICKS) {
                return;
            }
            // The size check keeps server menus that only look like a chest out of the memory.
            int size = storageSlots(menu).size();
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof EnderChestBlockEntity) {
                enderChest = size == 27;
            } else if (be instanceof RandomizableContainerBlockEntity c && isStorage(be)) {
                BlockPos other = otherHalf(be);
                if (size == c.getContainerSize() * (other == null ? 1 : 2)) {
                    spot = key(pos, other);
                    otherHalf = secondKey(pos, other);
                }
            }
        }

        void contentsArrived() {
            // Never from the fulfillment area, and never from server menus, where a click may buy something.
            if (!filled && StackSquingClient.config().autoTake && (enderChest || spot != null) && !inArea()) {
                autoTake = new AutoTake(menu);
            }
            filled = true;
        }

        boolean inArea() {
            return spot != null && memory.dimension(dimension).inArea(spot, otherHalf);
        }
    }

    public static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClientSide()) {
                clicked = hit.getBlockPos().immutable();
                clickedAt = ticks;
            }
            return InteractionResult.PASS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(StorageTracker::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> save());
        RenderEventHandler.getInstance().registerWorldLastRenderer(new ContainerHighlight());
    }

    /** Blocks to outline in the current dimension. */
    public static List<BlockPos> highlighted() {
        return highlighted;
    }

    /** True for slots of the open container that hold a needed item, directly or inside a shulker box or bundle. */
    public static boolean wanted(Slot slot) {
        return wantedSlots.contains(slot);
    }

    /** The server sent the contents of a menu. */
    public static void onContents(int containerId) {
        Minecraft mc = Minecraft.getInstance();
        if (memory != null && mc.player != null) {
            syncOpen(mc);
            if (open != null && open.menu.containerId == containerId) {
                open.contentsArrived();
            }
        }
    }

    private static void tick(Minecraft mc) {
        ticks++;
        syncWorld(mc);
        if (memory == null || mc.player == null) {
            return;
        }
        boolean changed = syncOpen(mc) || level != mc.level;
        level = mc.level;
        Map<String, Integer> now = StackSquingClient.state().needed();
        if (!now.equals(needed)) {
            setNeeded(now);
            changed = true;
        }
        updateOpen();
        if (open != null && open.autoTake != null && !open.autoTake.tick(mc, needed)) {
            open.autoTake = null;
        }
        if (ticks % SCAN_TICKS == 0) {
            scan(mc);
            changed = true;
        }
        boolean areaChanged = updateArea();
        if (changed || areaChanged) {
            refresh(mc);
        }
        if (areaChanged) {
            StorageMemory.Dimension d = memory.dimension(id(level));
            InfoUtils.printActionbarMessage(d.area.isEmpty() ? "stacksquing.area.cleared" : "stacksquing.area.set",
                    d.containersInArea());
        }
        if (ticks % SAVE_TICKS == 0) {
            save();
        }
    }

    // ---- world ----

    private static void syncWorld(Minecraft mc) {
        ClientPacketListener current = mc.level == null ? null : mc.getConnection();
        if (current == connection) {
            return;
        }
        CommandProcessor state = StackSquingClient.state();
        if (memory != null) {
            closeOpen();
            save();
            state.setStored(Map.of());
        }
        connection = current;
        memory = null;
        clicked = null;
        scanning = false;
        highlighted = List.of();
        if (current != null) {
            file = FabricLoader.getInstance().getConfigDir().resolve("stacksquing").resolve("storage")
                    .resolve(worldName(mc) + ".json");
            memory = StorageMemory.load(file);
            if (state.list().isEmpty()) {
                state.onOpen();
            }
        }
    }

    // shortcut: servers behind one proxy address share a file, split it by server brand or name if they clash
    private static String worldName(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        return server == null ? "server_" + StringUtils.getWorldOrServerName()
                : "world_" + server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
    }

    private static void save() {
        if (memory == null || !unsaved) {
            return;
        }
        unsaved = false;
        try {
            memory.save(file);
        } catch (IOException e) {
            LOGGER.error("Failed to save container contents to {}", file, e);
        }
    }

    // ---- the open container ----

    private static boolean syncOpen(Minecraft mc) {
        AbstractContainerMenu menu = mc.player.containerMenu;
        if (open != null && open.menu == menu) {
            return false;
        }
        boolean closed = closeOpen();
        if (menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof HopperMenu
                || menu instanceof DispenserMenu) {
            open = new Open(menu, mc.level);
        }
        return closed;
    }

    private static boolean closeOpen() {
        if (open == null) {
            return false;
        }
        Open o = open;
        open = null;
        wantedSlots = Set.of();
        StackSquingClient.state().setPinned(Set.of());
        if (!o.filled) {
            return false;
        }
        Map<String, Integer> items = new HashMap<>();
        for (Slot slot : storageSlots(o.menu)) {
            count(slot.getItem(), 1, items);
        }
        if (o.enderChest) {
            setEnderChest(items);
        } else if (o.spot != null) {
            unsaved |= memory.dimension(o.dimension).put(o.spot, new Container(o.otherHalf, items));
        }
        closes++;
        return true;
    }

    /** Red slots, and the rows at the top of the book. Rows stay up until the container closes or they are done. */
    private static void updateOpen() {
        if (open == null) {
            return;
        }
        Set<Slot> slots = new HashSet<>();
        if (StackSquingClient.config().highlightContainers && !open.inArea()) {
            for (Slot slot : storageSlots(open.menu)) {
                Map<String, Integer> items = new HashMap<>();
                count(slot.getItem(), 1, items);
                items.keySet().retainAll(neededIds);
                if (!items.isEmpty()) {
                    slots.add(slot);
                    items.keySet().forEach(id -> open.pinned.add(name(id)));
                }
            }
        }
        wantedSlots = slots;
        open.pinned.retainAll(needed.keySet());
        StackSquingClient.state().setPinned(open.pinned);
    }

    private static List<Slot> storageSlots(AbstractContainerMenu menu) {
        return menu.slots.stream().filter(s -> !(s.container instanceof Inventory)).toList();
    }

    // ---- reading containers ----

    /** Singleplayer only: reads the loaded containers around the player on the server thread. */
    // shortcut: reads every loaded container once a second, skip unchanged ones if big storages cost server time
    private static void scan(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || scanning || StackSquingClient.state().list().isEmpty()) {
            return;
        }
        scanning = true;
        StorageMemory target = memory;
        int startedAt = closes;
        int radius = mc.options.getEffectiveRenderDistance();
        var player = mc.player.getUUID();
        server.execute(() -> {
            Map<Spot, Container> found = new HashMap<>();
            Map<String, Integer> ender = new HashMap<>();
            ServerPlayer p = server.getPlayerList().getPlayer(player);
            String dimension = p == null ? "" : id(p.level());
            if (p != null) {
                p.getEnderChestInventory().forEach(stack -> count(stack, 1, ender));
                var chunks = p.level().getChunkSource();
                forChunks(p.blockPosition(), radius, chunks::getChunkNow,
                        chunk -> chunk.getBlockEntities().values().forEach(be -> read(be, chunks::getChunkNow, found)));
            }
            mc.execute(() -> {
                if (memory != target) {
                    return;
                }
                scanning = false;
                if (p != null && closes == startedAt) {
                    found.forEach((spot, c) -> unsaved |= memory.dimension(dimension).put(spot, c));
                    setEnderChest(ender);
                }
            });
        });
    }

    private static void read(BlockEntity be, ChunkGetter chunks, Map<Spot, Container> found) {
        if (!isStorage(be)) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        BlockPos other = otherHalf(be);
        List<BlockEntity> parts = List.of(be);
        if (other != null) {
            LevelChunk chunk = chunks.get(other.getX() >> 4, other.getZ() >> 4);
            BlockEntity second = chunk == null ? null : chunk.getBlockEntity(other);
            // Handled once, from its first half, and only when both halves can be read.
            if (pos.compareTo(other) > 0 || second == null) {
                return;
            }
            parts = List.of(be, second);
        }
        Map<String, Integer> items = new HashMap<>();
        for (BlockEntity part : parts) {
            // Reading an unopened structure chest would generate its loot.
            if (!(part instanceof RandomizableContainerBlockEntity c) || c.getLootTable() != null) {
                return;
            }
            for (int i = 0; i < c.getContainerSize(); i++) {
                count(c.getItem(i), 1, items);
            }
        }
        found.put(key(pos, other), new Container(secondKey(pos, other), items));
    }

    /** Adds the stack and everything packed inside it. */
    static void count(ItemInstance stack, int times, Map<String, Integer> into) {
        if (stack instanceof ItemStack s && s.isEmpty()) {
            return;
        }
        int n = stack.count() * times;
        into.merge(BuiltInRegistries.ITEM.getKey(stack.typeHolder().value()).toString(), n, Integer::sum);
        ItemContainerContents box = stack.get(DataComponents.CONTAINER);
        if (box != null) {
            box.nonEmptyItems().forEach(inner -> count(inner, n, into));
        }
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) {
            bundle.items().forEach(inner -> count(inner, n, into));
        }
    }

    private static void setEnderChest(Map<String, Integer> items) {
        if (!items.equals(memory.enderChest)) {
            memory.enderChest = items;
            unsaved = true;
        }
    }

    // ---- results ----

    private static void setNeeded(Map<String, Integer> now) {
        needed = now;
        neededIds = new HashSet<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (now.containsKey(ItemNames.name(item))) {
                neededIds.add(BuiltInRegistries.ITEM.getKey(item).toString());
            }
        }
    }

    private static boolean holdsNeeded(Map<String, Integer> items) {
        return items.keySet().stream().anyMatch(neededIds::contains);
    }

    private static boolean updateArea() {
        StorageMemory.Dimension dimension = memory.dimension(id(level));
        List<StorageMemory.Box> selected = FulfillmentArea.selected(level);
        if (selected == null || selected.equals(dimension.area)) {
            return false;
        }
        dimension.area = selected;
        unsaved = true;
        return true;
    }

    private static void refresh(Minecraft mc) {
        var chunks = mc.level.getChunkSource();
        StorageMemory.Dimension dimension = memory.dimension(id(mc.level));
        List<BlockPos> found = new ArrayList<>();
        for (Map.Entry<Spot, Container> e : List.copyOf(dimension.containers.entrySet())) {
            Spot spot = e.getKey();
            LevelChunk chunk = chunks.getChunkNow(spot.x() >> 4, spot.z() >> 4);
            if (chunk == null) {
                continue;
            }
            BlockEntity be = chunk.getBlockEntity(pos(spot));
            if (be == null || !isStorage(be)) {
                dimension.containers.remove(spot);
                unsaved = true;
                continue;
            }
            // Chests can be joined or split after they were read.
            BlockPos other = otherHalf(be);
            Spot key = key(be.getBlockPos(), other);
            Container container = new Container(secondKey(be.getBlockPos(), other), e.getValue().items());
            if (!key.equals(spot)) {
                dimension.containers.remove(spot);
                dimension.containers.putIfAbsent(key, container);
                unsaved = true;
            } else {
                unsaved |= dimension.put(spot, container);
            }
            if (holdsNeeded(container.items()) && !dimension.inArea(key, container.otherHalf())) {
                found.add(be.getBlockPos());
                if (other != null) {
                    found.add(other);
                }
            }
        }
        if (!StackSquingClient.config().highlightContainers) {
            found.clear();
        }
        if (StackSquingClient.config().highlightEnderChests && holdsNeeded(memory.enderChest)) {
            forChunks(mc.player.blockPosition(), mc.options.getEffectiveRenderDistance(), chunks::getChunkNow,
                    chunk -> chunk.getBlockEntities().values().forEach(be -> {
                        if (be instanceof EnderChestBlockEntity) {
                            found.add(be.getBlockPos());
                        }
                    }));
        }
        highlighted = found;

        Map<String, Integer> stored = new HashMap<>();
        memory.itemsInAreas().forEach((id, n) -> stored.merge(name(id), n, Integer::sum));
        StackSquingClient.state().setStored(stored);
    }

    // ---- helpers ----

    private interface ChunkGetter {
        LevelChunk get(int x, int z);
    }

    private static void forChunks(BlockPos center, int radius, ChunkGetter chunks, Consumer<LevelChunk> action) {
        int cx = center.getX() >> 4;
        int cz = center.getZ() >> 4;
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                LevelChunk chunk = chunks.get(x, z);
                if (chunk != null) {
                    action.accept(chunk);
                }
            }
        }
    }

    /** Chests, barrels, shulker boxes, hoppers, dispensers and droppers. */
    private static boolean isStorage(BlockEntity be) {
        return be instanceof RandomizableContainerBlockEntity && !(be instanceof CrafterBlockEntity);
    }

    private static BlockPos otherHalf(BlockEntity be) {
        BlockState state = be.getBlockState();
        return state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                ? ChestBlock.getConnectedBlockPos(be.getBlockPos(), state) : null;
    }

    private static Spot key(BlockPos pos, BlockPos other) {
        return spot(other == null || pos.compareTo(other) < 0 ? pos : other);
    }

    private static Spot secondKey(BlockPos pos, BlockPos other) {
        return other == null ? null : spot(pos.compareTo(other) < 0 ? other : pos);
    }

    static Spot spot(BlockPos pos) {
        return new Spot(pos.getX(), pos.getY(), pos.getZ());
    }

    private static BlockPos pos(Spot spot) {
        return new BlockPos(spot.x(), spot.y(), spot.z());
    }

    private static String id(Level level) {
        return level.dimension().identifier().toString();
    }

    static String name(String itemId) {
        return ItemNames.name(BuiltInRegistries.ITEM.getValue(Identifier.parse(itemId)));
    }
}
