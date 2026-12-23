package com.zibura.better_loot_zibura.event;

import com.zibura.better_loot_zibura.better_loot_zibura;
import com.zibura.better_loot_zibura.loot.condition.MatchBiomeRegistryCondition;
import com.zibura.better_loot_zibura.loot.function.FillSeedBundleFunction;
import com.zibura.better_loot_zibura.loot.condition.SynchronizedSlotCondition;
import com.zibura.better_loot_zibura.loot.unification.ConvertibleLootTableGenerator;
import com.zibura.better_loot_zibura.loot.unification.ConvertibleRecipePack;
import com.zibura.better_loot_zibura.loot.util.*;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Optional;

public final class CommonEvents {

    private CommonEvents() {}

    // ==========================================
    // 1. MOD 事件总线
    // ==========================================
    @EventBusSubscriber(modid = better_loot_zibura.MOD_ID)
    public static class ModBusEvents {

        @SubscribeEvent
        public static void onCommonSetup(FMLCommonSetupEvent event) {
            event.enqueueWork(AllDataLoader::loadAllData);
        }

        @SubscribeEvent
        public static void onAddPackFinders(
                AddPackFindersEvent event
        ) {
            if (event.getPackType() != PackType.SERVER_DATA) {
                return;
            }

            PackLocationInfo location =
                    new PackLocationInfo(
                            better_loot_zibura.MOD_ID
                                    + ":convertible_recipes",
                            Component.literal(
                                    "Better Loot Convertible Recipes"
                            ),
                            PackSource.BUILT_IN,
                            Optional.empty()
                    );

            Pack.ResourcesSupplier supplier =
                    new Pack.ResourcesSupplier() {

                        @Override
                        public PackResources openPrimary(
                                PackLocationInfo location
                        ) {
                            return new ConvertibleRecipePack();
                        }

                        @Override
                        public PackResources openFull(
                                PackLocationInfo location,
                                Pack.Metadata metadata
                        ) {
                            return new ConvertibleRecipePack();
                        }
                    };

            Pack pack = Pack.readMetaAndCreate(
                    location,
                    supplier,
                    PackType.SERVER_DATA,
                    new PackSelectionConfig(
                            true,
                            Pack.Position.TOP,
                            false
                    )
            );

            if (pack != null) {
                event.addRepositorySource(
                        consumer -> consumer.accept(pack)
                );
            }
        }
    }

    @EventBusSubscriber(modid = better_loot_zibura.MOD_ID)
    public static class ModLootFunctions {

        public static LootItemFunctionType<FillSeedBundleFunction>
                FILL_SEED_BUNDLE;

        @SubscribeEvent
        public static void onRegister(RegisterEvent event) {

            event.register(
                    Registries.LOOT_FUNCTION_TYPE,
                    helper -> {
                        FILL_SEED_BUNDLE =
                                new LootItemFunctionType<>(
                                        FillSeedBundleFunction.CODEC
                                );

                        helper.register(
                                Identifier.fromNamespaceAndPath(
                                        better_loot_zibura.MOD_ID,
                                        "fill_seed_bundle"
                                ),
                                FILL_SEED_BUNDLE
                        );
                    }
            );

            event.register(
                    Registries.LOOT_CONDITION_TYPE,
                    helper -> {

                        MatchBiomeRegistryCondition.TYPE =
                                new LootItemConditionType(
                                        MatchBiomeRegistryCondition.CODEC
                                );

                        helper.register(
                                Identifier.fromNamespaceAndPath(
                                        better_loot_zibura.MOD_ID,
                                        "match_biome_registry"
                                ),
                                MatchBiomeRegistryCondition.TYPE
                        );

                        SynchronizedSlotCondition.TYPE =
                                new LootItemConditionType(
                                        SynchronizedSlotCondition.CODEC
                                );

                        helper.register(
                                Identifier.fromNamespaceAndPath(
                                        better_loot_zibura.MOD_ID,
                                        "synchronized_slot"
                                ),
                                SynchronizedSlotCondition.TYPE
                        );
                    }
            );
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

        @SubscribeEvent
        public static void onServerStarted(
                ServerStartedEvent event
        ) {
            ConvertibleLootTableGenerator.injectIntoServer(
                    event.getServer()
            );
        }
    }
}