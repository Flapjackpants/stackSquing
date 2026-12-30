package com.flapjackpants.stacksquing.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Material lists only store display names, so items are matched by name in the current language. */
public final class ItemNames {
    private static final Map<String, ItemStack> BY_NAME = new HashMap<>();
    private static final Map<Item, String> BY_ITEM = new HashMap<>();
    private static String language;

    private ItemNames() {
    }

    private static void refresh() {
        String current = Minecraft.getInstance().getLanguageManager().getSelected();
        if (current.equals(language)) {
            return;
        }
        language = current;
        BY_NAME.clear();
        BY_ITEM.clear();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item != Items.AIR) {
                ItemStack stack = item.getDefaultInstance();
                String name = item.getName(stack).getString();
                BY_NAME.putIfAbsent(name, stack);
                BY_ITEM.put(item, name);
            }
        }
    }

    /** EMPTY when no item has this name. */
    public static ItemStack stack(String name) {
        refresh();
        return BY_NAME.getOrDefault(name, ItemStack.EMPTY);
    }

    /** Name as it appears in a material list, ignoring anvil renames. */
    public static String name(Item item) {
        refresh();
        return BY_ITEM.getOrDefault(item, "");
    }
}
