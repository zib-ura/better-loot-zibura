package com.zibura.better_loot_zibura.loot.util;

import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

public final class ItemLookup {
    private ItemLookup() {}

    /** Return null for missing items or stacks rewritten by replacement mods. */
    public static Item findValidItem(String id) {
        Identifier key = id == null ? null : Identifier.tryParse(id);
        if (key == null || !Registries.ITEM.containsId(key)) return null;
        Item item = Registries.ITEM.get(key);
        return isValid(item) ? item : null;
    }

    public static boolean isValid(Item item) {
        return item != null && item != Items.AIR && matchesOriginal(new ItemStack(item), item);
    }

    public static boolean matchesOriginal(ItemStack stack, Item expected) {
        return !stack.isEmpty() && stack.getItem() == expected;
    }
}
