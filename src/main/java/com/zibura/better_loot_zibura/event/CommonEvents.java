package com.zibura.better_loot_zibura.event;

import com.zibura.better_loot_zibura.better_loot_zibura;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import com.zibura.better_loot_zibura.loot.condition.MatchBiomeRegistryCondition;
import com.zibura.better_loot_zibura.loot.condition.SynchronizedSlotCondition;
import com.zibura.better_loot_zibura.loot.function.FillSeedBundleFunction;
import com.zibura.better_loot_zibura.loot.unification.ConvertibleLootTableGenerator;
import com.zibura.better_loot_zibura.loot.unification.ValidConversionCondition;
import com.zibura.better_loot_zibura.loot.util.LootBindingLoader;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.loot.v2.LootTableEvents;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
import net.minecraft.loot.condition.LootConditionType;
import net.minecraft.loot.function.LootFunctionType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class CommonEvents implements ModInitializer {

    public static LootFunctionType FILL_SEED_BUNDLE;

    @Override
    public void onInitialize() {
        ResourceConditions.register(ValidConversionCondition.ID, ValidConversionCondition::test);
        registerLootTypes();
        LootTableEvents.MODIFY.register((resources, manager, id, builder, source) -> {
            if (BetterLootConfig.enableLootAdditionsAndPacks) {
                LootBindingLoader.applyBinding(id, builder);
            }
        });
        LootTableEvents.ALL_LOADED.register((resources, manager) ->
                ConvertibleLootTableGenerator.injectIntoManager(manager));
    }

    private void registerLootTypes() {
        FILL_SEED_BUNDLE = Registry.register(
                Registries.LOOT_FUNCTION_TYPE,
                new Identifier(better_loot_zibura.MOD_ID, "fill_seed_bundle"),
                new LootFunctionType(new FillSeedBundleFunction.Serializer())
        );

        MatchBiomeRegistryCondition.TYPE = Registry.register(
                Registries.LOOT_CONDITION_TYPE,
                new Identifier(better_loot_zibura.MOD_ID, "match_biome_registry"),
                new LootConditionType(new MatchBiomeRegistryCondition.Serializer())
        );

        SynchronizedSlotCondition.TYPE = Registry.register(
                Registries.LOOT_CONDITION_TYPE,
                new Identifier(better_loot_zibura.MOD_ID, "synchronized_slot"),
                new LootConditionType(new SynchronizedSlotCondition.Serializer())
        );
    }
}
