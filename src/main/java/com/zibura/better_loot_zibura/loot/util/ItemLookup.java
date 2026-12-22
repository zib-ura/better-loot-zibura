package com.zibura.better_loot_zibura.loot.util;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

public final class ItemLookup {
    private ItemLookup() {}

    /** 只接受创建物品堆后仍保留原身份的物品，跳过 OEI 等模组替换的条目。 */
    @Nullable
    public static Item findValidItem(@Nullable String id) {
        ResourceLocation key = id == null ? null : ResourceLocation.tryParse(id);
        if (key == null) return null;

        Item item = ForgeRegistries.ITEMS.getValue(key);
        if (item == null || item == Items.AIR) return null;

        return matchesOriginal(new ItemStack(item), item) ? item : null;
    }

    public static boolean matchesOriginal(ItemStack stack, Item expected) {
        return !stack.isEmpty() && stack.getItem() == expected;
    }
}
