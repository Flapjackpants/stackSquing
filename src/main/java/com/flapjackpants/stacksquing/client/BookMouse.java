package com.flapjackpants.stacksquing.client;

import com.flapjackpants.stacksquing.config.ModConfig;
import com.flapjackpants.stacksquing.core.CommandProcessor;
import com.flapjackpants.stacksquing.core.DisplayRow;
import com.flapjackpants.stacksquing.core.DisplayRowKind;
import com.flapjackpants.stacksquing.core.GroupEditing;
import com.flapjackpants.stacksquing.core.GroupStore;
import com.flapjackpants.stacksquing.core.ItemGroup;
import com.flapjackpants.stacksquing.core.MaterialItem;
import com.flapjackpants.stacksquing.core.StackSize;
import com.flapjackpants.stacksquing.core.Supergroup;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/** Clicks, drags and menus on one drawn book. Every handler returns true when it used the event. */
final class BookMouse {
    private static final int DRAG_START = 3, PIXELS_PER_STEP = 4;
    private static final long SCROLL_INTERVAL_MS = 150;

    private final Screen screen;
    private final Font font;
    private final BookRenderer renderer;

    private BookMenu menu;
    private DisplayRow pressed;
    private boolean pressedQuantity;
    private boolean dragging;
    private double pressX;
    private double pressY;
    private double stepAnchor;
    private int amount;
    private long lastScroll;

    BookMouse(Screen screen, Font font, BookRenderer renderer) {
        this.screen = screen;
        this.font = font;
        this.renderer = renderer;
    }

    private static CommandProcessor state() {
        return StackSquingClient.state();
    }

    private static GroupStore groups() {
        return StackSquingClient.groups();
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("stacksquing.menu." + key, args);
    }

    // ---- events ----

    boolean click(MouseButtonEvent event) {
        double x = event.x();
        double y = event.y();
        if (menu != null) {
            BookMenu open = menu;
            Runnable action = event.isLeftMouse() ? open.actionAt(x, y) : null;
            if (action != null || !open.contains(x, y)) {
                closeMenu();
            }
            if (action != null) {
                action.run();
            }
            return true;
        }
        if (!renderer.contains(x, y) || renderer.overInput(x, y)) {
            return false;
        }
        BookRenderer.Tool tool = renderer.toolAt(x, y);
        if (tool != null && event.isLeftMouse()) {
            useTool(tool, (int) x, (int) y);
            return true;
        }
        DisplayRow row = renderer.rowAt(x, y);
        if (row == null || row.kind() == DisplayRowKind.SEPARATOR) {
            if (event.isRightMouse()) {
                cancelDrag();
                openToolMenu((int) x, (int) y);
            }
            return true;
        }
        if (event.isRightMouse()) {
            cancelDrag();
            openRowMenu(row, (int) x, (int) y);
        } else if (event.isLeftMouse()) {
            pressed = row;
            pressedQuantity = row.kind() == DisplayRowKind.ITEM && renderer.overQuantity(row, x);
            dragging = false;
            pressX = x;
            pressY = y;
        }
        return true;
    }

    boolean drag(MouseButtonEvent event) {
        if (pressed == null) {
            return menu != null;
        }
        if (!dragging) {
            if (Math.hypot(event.x() - pressX, event.y() - pressY) < DRAG_START) {
                return true;
            }
            dragging = true;
            stepAnchor = pressY;
            if (pressedQuantity) {
                MaterialItem item = pressedItem();
                if (item == null) {
                    cancelDrag();
                    return true;
                }
                amount = item.fulfilled ? item.missing : item.partial;
            }
        }
        if (pressedQuantity) {
            dragAmount(event);
        }
        return true;
    }

    /** Dragging up gathers more. */
    private void dragAmount(MouseButtonEvent event) {
        MaterialItem item = pressedItem();
        if (item == null) {
            cancelDrag();
            return;
        }
        int steps = (int) ((stepAnchor - event.y()) / PIXELS_PER_STEP);
        if (steps != 0) {
            stepAnchor -= steps * PIXELS_PER_STEP;
            int size = event.hasShiftDown() ? StackSize.maxStackSize(item.name) : 1;
            amount = Math.clamp((long) amount + (long) steps * size, 0, item.missing);
        }
        renderer.setPreview(pressed.itemIndex(), amount);
        state().setStatus(Component.translatable("stacksquing.book.gathered", amount, item.missing).getString());
    }

    private MaterialItem pressedItem() {
        return state().list().filter(l -> pressed.itemIndex() < l.items.size())
                .map(l -> l.items.get(pressed.itemIndex())).orElse(null);
    }

    boolean release(MouseButtonEvent event) {
        if (pressed == null || !event.isLeftMouse()) {
            return menu != null || pressed != null;
        }
        DisplayRow row = pressed;
        boolean wasDragging = dragging;
        boolean quantity = pressedQuantity;
        cancelDrag();
        if (!wasDragging) {
            if (row.kind() == DisplayRowKind.ITEM) {
                state().toggleItem(row.itemIndex());
            }
        } else if (quantity) {
            state().setGathered(row.itemIndex(), amount);
        } else {
            drop(row, event.x(), event.y());
        }
        return true;
    }

    boolean scroll(double x, double y, double vertical) {
        int delta = -(int) Math.signum(vertical);
        if (menu != null) {
            menu.scrollBy(delta);
            return true;
        }
        if (!renderer.contains(x, y)) {
            return false;
        }
        renderer.scrollBy(delta);
        return true;
    }

    boolean key(KeyEvent event) {
        if (menu == null) {
            return false;
        }
        if (event.isEscape()) {
            closeMenu();
        } else {
            menu.keyPressed(event, this::closeMenu);
        }
        return true;
    }

    boolean charTyped(CharacterEvent event) {
        if (menu == null) {
            return false;
        }
        menu.charTyped(event);
        return true;
    }

    void closeMenu() {
        if (menu != null) {
            menu.close();
            menu = null;
        }
    }

    private void cancelDrag() {
        pressed = null;
        dragging = false;
        renderer.setPreview(-1, 0);
    }

    // ---- drawing ----

    /** Drop target, dragged label, tool name and open menu, over the finished page. */
    void draw(GuiGraphicsExtractor g) {
        int x = g.mouseX();
        int y = g.mouseY();
        g.nextStratum();
        if (menu != null) {
            menu.draw(g);
            return;
        }
        if (dragging && pressedQuantity) {
            g.requestCursor(CursorTypes.RESIZE_NS);
            return;
        }
        if (dragging) {
            autoScroll(y);
            renderer.drawDropTarget(g, x, y, pressed.kind() == DisplayRowKind.ITEM);
            drawLabel(g, pressed.kind() == DisplayRowKind.ITEM ? ItemNames.stack(pressed.label()) : ItemStack.EMPTY,
                    Component.literal(pressed.label()), x, y);
            return;
        }
        BookRenderer.Tool tool = renderer.toolAt(x, y);
        if (tool != null) {
            drawLabel(g, ItemStack.EMPTY, tool.tooltip(), x, y);
            return;
        }
        DisplayRow row = renderer.rowAt(x, y);
        if (row != null && row.kind() == DisplayRowKind.ITEM) {
            g.requestCursor(renderer.overQuantity(row, x) ? CursorTypes.RESIZE_NS : CursorTypes.POINTING_HAND);
        }
    }

    private void autoScroll(int y) {
        int direction = renderer.scrollEdge(y);
        long now = Util.getMillis();
        if (direction != 0 && now - lastScroll >= SCROLL_INTERVAL_MS) {
            lastScroll = now;
            renderer.scrollBy(direction);
        }
    }

    private void drawLabel(GuiGraphicsExtractor g, ItemStack icon, Component label, int x, int y) {
        int iconWidth = icon.isEmpty() ? 0 : BookRenderer.ICON_WIDTH;
        int width = iconWidth + font.width(label) + 6;
        int left = Math.max(0, Math.min(x + 8, screen.width - width));
        int top = Math.max(0, y - 14);
        g.fill(left, top, left + width, top + 13, 0xF0181818);
        BookRenderer.drawIcon(g, icon, left + 3, top + 2);
        g.text(font, label, left + 3 + iconWidth, top + 3, 0xFFFFFFFF, false);
    }

    // ---- toolbar ----

    /** The bottom buttons as a menu, which also reaches them while the command line hides the buttons. */
    private void openToolMenu(int x, int y) {
        List<BookMenu.Entry> entries = new ArrayList<>();
        for (BookRenderer.Tool tool : BookRenderer.Tool.values()) {
            entries.add(new BookMenu.Entry(tool.label(), () -> useTool(tool, x, y)));
        }
        open(text("book"), entries, x, y);
    }

    private void useTool(BookRenderer.Tool tool, int x, int y) {
        switch (tool) {
            case LISTS -> openLists(x, y);
            case GROUPS -> setScreen(new GroupsScreen(screen));
            case NEW_GROUP -> setScreen(new GroupEditScreen(screen, null, false, null, state()::refresh));
            case NEW_SUPERGROUP -> setScreen(new GroupEditScreen(screen, null, true, null, state()::refresh));
            case TOGGLE_FINISHED -> {
                ModConfig config = StackSquingClient.config();
                config.hideFulfilledGroups = !config.hideFulfilledGroups;
                StackSquingClient.saveConfig();
                state().refresh();
            }
        }
    }

    private static void setScreen(Screen next) {
        Minecraft.getInstance().gui.setScreen(next);
    }

    private void openLists(int x, int y) {
        List<BookMenu.Entry> entries = new ArrayList<>();
        Path open = state().list().map(l -> l.filePath).orElse(null);
        for (Path file : state().listFiles()) {
            String name = file.getFileName().toString().replaceAll("^material_list_|\\.txt$", "");
            entries.add(new BookMenu.Entry(Component.literal(file.equals(open) ? "✔ " + name : name),
                    () -> state().openFile(file)));
        }
        if (entries.isEmpty()) {
            state().setStatus("No material_list_*.txt found in " + StackSquingClient.listFolder());
            return;
        }
        open(text("lists"), entries, x, y);
    }

    private void open(Component title, List<BookMenu.Entry> entries, int x, int y) {
        menu = BookMenu.list(font, x, y, screen.width, screen.height, title, entries);
    }

    // ---- group changes ----

    private void saveGroups(String status) {
        state().setStatus(groups().save() ? status : "Failed to save groups.");
        state().refresh();
    }

    private void setMember(ItemGroup group, String name, boolean member) {
        GroupEditing.setMember(groups(), group, name, member);
        saveGroups((member ? "Added " + name + " to " : "Removed " + name + " from ") + group.name + ".");
    }

    private void moveOnlyTo(List<? extends ItemGroup> all, ItemGroup target, String name) {
        GroupEditing.moveOnlyTo(groups(), all, target, name);
        saveGroups("Moved " + name + " to " + target.name + ".");
    }

    private void drop(DisplayRow source, double x, double y) {
        boolean item = source.kind() == DisplayRowKind.ITEM;
        BookRenderer.Tool tool = renderer.toolAt(x, y);
        if (item && tool == BookRenderer.Tool.NEW_GROUP) {
            setScreen(new GroupEditScreen(screen, null, false, source.label(), state()::refresh));
            return;
        }
        if (source.kind() == DisplayRowKind.GROUP_HEADER && tool == BookRenderer.Tool.NEW_SUPERGROUP) {
            setScreen(new GroupEditScreen(screen, null, true, source.label(), state()::refresh));
            return;
        }
        DisplayRow over = renderer.rowAt(x, y);
        if (over == null || over.kind() == DisplayRowKind.SEPARATOR || source.kind() == DisplayRowKind.SUPERGROUP_HEADER
                || state().isPinned(over)) {
            return;
        }
        ItemGroup from = item ? source.group() : source.supergroup();
        ItemGroup to = item ? over.group() : over.supergroup();
        if (to == from || item && over.kind() == DisplayRowKind.SUPERGROUP_HEADER) {
            return;
        }
        if (to == null) {
            setMember(from, source.label(), false);
            return;
        }
        dropInto(item ? groups().groups() : groups().supergroups(), to, source.label(), (int) x, (int) y);
    }

    /** Asks whether to move or copy, unless there is nothing to move out of. */
    private void dropInto(List<? extends ItemGroup> all, ItemGroup target, String name, int x, int y) {
        boolean already = groups().matches(target, name);
        if (GroupEditing.othersContaining(groups(), all, target, name).isEmpty()) {
            if (already) {
                state().setStatus(name + " is already in " + target.name + ".");
            } else {
                setMember(target, name, true);
            }
            return;
        }
        List<BookMenu.Entry> entries = new ArrayList<>();
        entries.add(new BookMenu.Entry(text("move_only"), () -> moveOnlyTo(all, target, name)));
        if (!already) {
            entries.add(new BookMenu.Entry(text("copy"), () -> setMember(target, name, true)));
        }
        open(text("drop_title", name, target.name), entries, x, y);
    }

    // ---- context menus ----

    private void openRowMenu(DisplayRow row, int x, int y) {
        List<BookMenu.Entry> entries = new ArrayList<>();
        switch (row.kind()) {
            case ITEM -> itemEntries(entries, row, x, y);
            case GROUP_HEADER -> groupEntries(entries, row, x, y);
            default -> headerEntries(entries, row.supergroup(), true);
        }
        entries.add(new BookMenu.Entry(text("book_more"), () -> openToolMenu(x, y)));
        open(Component.literal(row.label()), entries, x, y);
    }

    private void itemEntries(List<BookMenu.Entry> entries, DisplayRow row, int x, int y) {
        int index = row.itemIndex();
        MaterialItem item = state().list().orElseThrow().items.get(index);
        if (!item.done()) {
            entries.add(new BookMenu.Entry(text("fulfill"), () -> state().toggleItem(index)));
        }
        if (item.fulfilled || item.partial > 0) {
            entries.add(new BookMenu.Entry(text("clear"), () -> state().setGathered(index, 0)));
        }
        entries.add(new BookMenu.Entry(text("set_amount"), () -> menu = BookMenu.input(font, x, y, screen.width,
                screen.height, text("amount_title"), value -> state().setGathered(index, value))));
        membershipEntries(entries, groups().groups(), row.group(), row.label(), "group", x, y);
        entries.add(new BookMenu.Entry(text("new_group"),
                () -> setScreen(new GroupEditScreen(screen, null, false, row.label(), state()::refresh))));
    }

    private void groupEntries(List<BookMenu.Entry> entries, DisplayRow row, int x, int y) {
        headerEntries(entries, row.group(), false);
        BookMenu.Entry delete = entries.removeLast();
        membershipEntries(entries, groups().supergroups(), row.supergroup(), row.label(), "supergroup", x, y);
        entries.add(new BookMenu.Entry(text("new_supergroup"),
                () -> setScreen(new GroupEditScreen(screen, null, true, row.label(), state()::refresh))));
        entries.add(delete);
    }

    /** kind is "group" or "supergroup"; from is the one the row was shown in, or null. */
    private void membershipEntries(List<BookMenu.Entry> entries, List<? extends ItemGroup> all, ItemGroup from,
                                   String name, String kind, int x, int y) {
        List<BookMenu.Entry> move = new ArrayList<>();
        List<BookMenu.Entry> copy = new ArrayList<>();
        for (ItemGroup g : all) {
            if (!g.enabled || g == from) {
                continue;
            }
            move.add(new BookMenu.Entry(Component.literal(g.name), () -> moveOnlyTo(all, g, name)));
            if (!groups().matches(g, name)) {
                copy.add(new BookMenu.Entry(Component.literal(g.name), () -> setMember(g, name, true)));
            }
        }
        if (!move.isEmpty()) {
            entries.add(new BookMenu.Entry(text("move_to_" + kind),
                    () -> open(text("move_to_" + kind), move, x, y)));
        }
        if (!copy.isEmpty()) {
            entries.add(new BookMenu.Entry(text("copy_to_" + kind),
                    () -> open(text("copy_to_" + kind), copy, x, y)));
        }
        if (from != null) {
            entries.add(new BookMenu.Entry(text("remove_from_" + kind), () -> setMember(from, name, false)));
        }
    }

    private void headerEntries(List<BookMenu.Entry> entries, ItemGroup group, boolean supergroup) {
        entries.add(new BookMenu.Entry(text("edit"),
                () -> setScreen(new GroupEditScreen(screen, group, supergroup, null, state()::refresh))));
        entries.add(new BookMenu.Entry(text("turn_off"), () -> {
            group.enabled = false;
            saveGroups("Turned off " + group.name + ". Turn it back on under Groups.");
        }));
        entries.add(new BookMenu.Entry(text("delete"),
                () -> confirmDelete(screen, group, () -> {
                    state().setStatus("Deleted " + group.name + ".");
                    state().refresh();
                })));
    }

    /** Asks, deletes, then returns to parent either way. */
    static void confirmDelete(Screen parent, ItemGroup group, Runnable onDeleted) {
        setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                if (group instanceof Supergroup) {
                    groups().removeSupergroup(group.name);
                } else {
                    groups().removeGroup(group.name);
                }
                onDeleted.run();
            }
            setScreen(parent);
        }, Component.translatable("stacksquing.config.group.delete_title", group.name),
                Component.translatable("stacksquing.config.group.delete_message")));
    }
}
