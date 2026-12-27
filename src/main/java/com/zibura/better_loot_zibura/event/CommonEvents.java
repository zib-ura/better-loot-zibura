package com.zibura.better_loot_zibura.event;

import com.zibura.better_loot_zibura.better_loot_zibura;
import com.zibura.better_loot_zibura.loot.condition.MatchBiomeRegistryCondition;
import com.zibura.better_loot_zibura.loot.condition.SynchronizedSlotCondition;
import com.zibura.better_loot_zibura.loot.function.FillSeedBundleFunction;
import com.zibura.better_loot_zibura.loot.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import com.zibura.better_loot_zibura.loot.unification.ValidConversionCondition;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryType;

public final class CommonEvents {
    public static LootItemFunctionType<FillSeedBundleFunction> FILL_SEED_BUNDLE;
    public static LootItemConditionType MATCH_BIOME_REGISTRY;
    public static LootItemConditionType SYNCHRONIZED_SLOT;
    public static LootPoolEntryType RESOLVED_ITEM;

    private CommonEvents() {}

    // ==========================================
    // 1. MOD 事件总线
    // ==========================================
    @EventBusSubscriber(modid = better_loot_zibura.MOD_ID)
    public static class ModLootFunctions {

        @SubscribeEvent
        public static void onRegister(RegisterEvent event) {
            event.register(NeoForgeRegistries.Keys.CONDITION_CODECS, helper ->
                    helper.register(ValidConversionCondition.ID, ValidConversionCondition.CODEC));

            // ==========================================
            // Loot Functions
            // ==========================================
            event.register(Registries.LOOT_POOL_ENTRY_TYPE, helper ->
                    helper.register(Identifier.fromNamespaceAndPath(better_loot_zibura.MOD_ID, "resolved_item"),
                            RESOLVED_ITEM = new LootPoolEntryType(ResolvedItemEntry.CODEC)));

            event.register(Registries.LOOT_FUNCTION_TYPE, helper -> {

                helper.register(
                        Identifier.fromNamespaceAndPath(
                                better_loot_zibura.MOD_ID,
                                "fill_seed_bundle"
                        ),
                        FILL_SEED_BUNDLE = new LootItemFunctionType<>(FillSeedBundleFunction.CODEC)
                );
            });

            // ==========================================
            // Loot Conditions
            // ==========================================
            event.register(Registries.LOOT_CONDITION_TYPE, helper -> {

                helper.register(
                        Identifier.fromNamespaceAndPath(
                                better_loot_zibura.MOD_ID,
                                "match_biome_registry"
                        ),
                        MATCH_BIOME_REGISTRY = new LootItemConditionType(MatchBiomeRegistryCondition.CODEC)
                );

                helper.register(
                        Identifier.fromNamespaceAndPath(
                                better_loot_zibura.MOD_ID,
                                "synchronized_slot"
                        ),
                        SYNCHRONIZED_SLOT = new LootItemConditionType(SynchronizedSlotCondition.CODEC)
                );
            });
        }
    }

    // ==========================================
    // 2. GAME 事件总线
    // ==========================================
    @EventBusSubscriber(modid = better_loot_zibura.MOD_ID)
    public static class ForgeBusEvents {

        @SubscribeEvent
        public static void onLootTableLoad(
                LootTableLoadEvent event
        ) {
            LootBindingLoader.applyBinding(event);
        }
    }
}
