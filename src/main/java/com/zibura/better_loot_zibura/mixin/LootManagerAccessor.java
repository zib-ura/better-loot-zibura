package com.zibura.better_loot_zibura.mixin;

import com.google.common.collect.Multimap;
import net.minecraft.loot.LootDataKey;
import net.minecraft.loot.LootDataType;
import net.minecraft.loot.LootManager;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(LootManager.class)
public interface LootManagerAccessor {
    @Accessor("keyToValue")
    Map<LootDataKey<?>, ?> betterLoot$getEntries();

    @Accessor("keyToValue")
    void betterLoot$setEntries(Map<LootDataKey<?>, ?> entries);

    @Accessor("typeToIds")
    Multimap<LootDataType<?>, Identifier> betterLoot$getIds();

    @Accessor("typeToIds")
    void betterLoot$setIds(Multimap<LootDataType<?>, Identifier> ids);
}
