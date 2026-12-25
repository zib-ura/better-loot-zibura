package com.zibura.better_loot_zibura.loot.unification;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.resources.Identifier;
import java.util.Set;

public final class ConversionBuckets {
    private ConversionBuckets() {}

    public static final String GROUP = "better_loot_zibura:bucket_conversion";
    private static final Set<String> SPECIAL = Set.of(
            "minecraft:powder_snow_bucket",
            "minecraft:cod_bucket",
            "minecraft:salmon_bucket",
            "minecraft:pufferfish_bucket",
            "minecraft:tropical_fish_bucket",
            "minecraft:axolotl_bucket",
            "minecraft:tadpole_bucket",
            "minecraft:sulfur_cube_bucket"
    );

    public static boolean contains(Item item) {
        return containsId(BuiltInRegistries.ITEM.getKey(item));
    }

    public static boolean containsId(Identifier id) {
        return id != null && SPECIAL.contains(id.toString());
    }
}
