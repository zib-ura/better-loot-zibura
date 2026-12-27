package com.zibura.better_loot_zibura.loot.util;

import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ItemLookup {
    private ItemLookup() {}

    /** Return null for missing items or stacks rewritten by replacement mods. */
    public static Item findValidItem(String id) {
        Identifier key = id == null ? null : Identifier.tryParse(id);
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) return null;
        Item item = BuiltInRegistries.ITEM.getValue(key);
        return isValid(item) ? item : null;
    }

    public static boolean isValid(Item item) {
        if (item == null || item == Items.AIR) return false;
        // Loot tables load before the first component binding. Recheck stacks once available.
        return !item.builtInRegistryHolder().areComponentsBound() || matchesOriginal(new ItemStack(item), item);
    }

    public static boolean matchesOriginal(ItemStack stack, Item expected) {
        return !stack.isEmpty() && stack.getItem() == expected;
    }
}
