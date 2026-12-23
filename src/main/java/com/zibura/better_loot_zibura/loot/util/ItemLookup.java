package com.zibura.better_loot_zibura.loot.util;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ItemLookup {
    private ItemLookup() {}

    /** Return null for missing items or stacks rewritten by replacement mods. */
    public static Item findValidItem(String id) {
        ResourceLocation key = id == null ? null : ResourceLocation.tryParse(id);
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) return null;
        Item item = BuiltInRegistries.ITEM.get(key);
        return isValid(item) ? item : null;
    }

    public static boolean isValid(Item item) {
        return item != null && item != Items.AIR && matchesOriginal(new ItemStack(item), item);
    }

    public static boolean matchesOriginal(ItemStack stack, Item expected) {
        return !stack.isEmpty() && stack.getItem() == expected;
    }
}
