package com.flapjackpants.stacksquing.client.storage;

import com.flapjackpants.stacksquing.client.ItemNames;
import com.flapjackpants.stacksquing.client.StackSquingClient;
import com.flapjackpants.stacksquing.core.TakePlan;
import com.flapjackpants.stacksquing.core.TakePlan.Stack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Moves needed items out of the container that was just opened, with ordinary clicks. */
final class AutoTake {
    private static final int LEFT = 0;
    private static final int RIGHT = 1;
    private static final int CLICKS_PER_TICK = 40;
    /** Gives up if the server keeps undoing the moves. */
    private static final int MAX_TICKS = 200;

    private final AbstractContainerMenu menu;
    private int ticksLeft = MAX_TICKS;
    private int clicks;

    AutoTake(AbstractContainerMenu menu) {
        this.menu = menu;
    }

    /** Plans again from what the slots hold now, so changes made meanwhile are respected. False when finished. */
    boolean tick(Minecraft mc, Map<String, Integer> needed) {
        if (mc.player.isSpectator() || !menu.getCarried().isEmpty() || ticksLeft-- <= 0) {
            return false;
        }
        TakePlan plan = plan(mc, needed);
        if (plan.inventoryFull()) {
            StackSquingClient.state().setStatus("Warning: inventory full, not everything was taken.");
        }
        clicks = 0;
        for (TakePlan.Take take : plan.takes()) {
            if (clicks >= CLICKS_PER_TICK) {
                return true;
            }
            move(mc, take);
            if (!menu.getCarried().isEmpty()) {
                return false;
            }
        }
        return false;
    }

    private TakePlan plan(Minecraft mc, Map<String, Integer> needed) {
        Map<String, Integer> left = new HashMap<>(needed);
        Map<String, Integer> carried = new HashMap<>();
        mc.player.getInventory().forEach(stack -> StorageTracker.count(stack, 1, carried));
        carried.forEach((id, n) -> left.computeIfPresent(StorageTracker.name(id), (name, want) -> want - n));

        List<ItemStack> kinds = new ArrayList<>();
        List<Stack> container = new ArrayList<>();
        List<Stack> inventory = new ArrayList<>();
        for (Slot slot : menu.slots) {
            ItemStack stack = slot.getItem();
            Stack s = new Stack(slot.index, kind(kinds, stack), stack.isEmpty() ? "" : ItemNames.name(stack.getItem()),
                    stack.getCount(), stack.getMaxStackSize());
            if (slot.container instanceof Inventory) {
                inventory.add(s);
            } else if (slot.mayPickup(mc.player) && !packed(stack)) {
                container.add(s);
            }
        }
        return TakePlan.of(container, inventory, left, StackSquingClient.config().autoTakeKeep);
    }

    /** A needed shulker box should not come along with somebody's belongings inside. */
    private static boolean packed(ItemStack stack) {
        var contents = stack.get(DataComponents.CONTAINER);
        return contents != null && contents.nonEmptyItems().iterator().hasNext();
    }

    private static int kind(List<ItemStack> kinds, ItemStack stack) {
        if (stack.isEmpty()) {
            return -1;
        }
        for (int i = 0; i < kinds.size(); i++) {
            if (ItemStack.isSameItemSameComponents(kinds.get(i), stack)) {
                return i;
            }
        }
        kinds.add(stack);
        return kinds.size() - 1;
    }

    /** Picks the stack up and either puts the kept items back one by one or hands the taken ones out one by one. */
    private void move(Minecraft mc, TakePlan.Take take) {
        int stays = take.count() - take.amount();
        click(mc, take.slot(), LEFT);
        if (stays <= take.amount()) {
            for (int i = 0; i < stays; i++) {
                click(mc, take.slot(), RIGHT);
            }
            take.drops().forEach(drop -> click(mc, drop.slot(), LEFT));
        } else {
            for (TakePlan.Drop drop : take.drops()) {
                for (int i = 0; i < drop.amount(); i++) {
                    click(mc, drop.slot(), RIGHT);
                }
            }
            click(mc, take.slot(), LEFT);
        }
    }

    private void click(Minecraft mc, int slot, int button) {
        mc.gameMode.handleContainerInput(menu.containerId, slot, button, ContainerInput.PICKUP, mc.player);
        clicks++;
    }
}
