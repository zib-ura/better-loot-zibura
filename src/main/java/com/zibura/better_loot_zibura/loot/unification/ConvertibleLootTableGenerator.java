package com.zibura.better_loot_zibura.loot.unification;

import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import com.zibura.better_loot_zibura.better_loot_zibura;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import net.minecraft.item.Item;
import net.minecraft.loot.LootDataKey;
import net.minecraft.loot.LootDataType;
import net.minecraft.loot.LootManager;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.loot.entry.ItemEntry;
import net.minecraft.loot.provider.number.ConstantLootNumberProvider;
import net.minecraft.registry.Registries;
import com.google.common.collect.ImmutableSetMultimap;
import com.zibura.better_loot_zibura.mixin.LootManagerAccessor;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ConvertibleLootTableGenerator {
    private static final Logger LOGGER = LoggerFactory.getLogger("ConvertibleLoot");
    private static final Map<Identifier, LootTable> GENERATED_TABLES = new ConcurrentHashMap<>();

    private ConvertibleLootTableGenerator() {}

    public static void rebuildConvertibleLootTables() {
        GENERATED_TABLES.clear();
        if (!BetterLootConfig.enableLootTables) {
            return;
        }

        // 假定 ItemUnificationSolver 也是 Map<String, List<String>> 结构
        for (Map.Entry<String, List<String>> entry : ItemUnificationSolver.CONVERTIBLE_MAP.entrySet()) {
            String groupKey = entry.getKey();
            List<String> itemIds = entry.getValue();
            if (itemIds == null || itemIds.isEmpty()) continue;

            LootPool.Builder poolBuilder = LootPool.builder()
                    .rolls(ConstantLootNumberProvider.create(1.0F));

            int validItemCount = 0;
            for (String itemId : itemIds) {
                Identifier itemIdentifier = Identifier.tryParse(itemId);
                if (itemIdentifier != null && Registries.ITEM.containsId(itemIdentifier)) {
                    Item item = Registries.ITEM.get(itemIdentifier);
                    if (ItemLookup.isValid(item)) {
                        poolBuilder.with(ItemEntry.builder(item).weight(1));
                        validItemCount++;
                    }
                }
            }

            if (validItemCount > 0) {
                Identifier tableId = new Identifier(better_loot_zibura.MOD_ID, "convertible/" + groupKey);
                LootTable lootTable = LootTable.builder()
                        .type(LootContextTypes.GENERIC) // 或使用 LootContextTypes.CHEST / ALL 等
                        .pool(poolBuilder)
                        .build();

                GENERATED_TABLES.put(tableId, lootTable);
            }
        }
        LOGGER.debug("Successfully built {} convertible loot tables", GENERATED_TABLES.size());
    }

    public static void injectIntoManager(LootManager manager) {
        rebuildConvertibleLootTables();
        if (GENERATED_TABLES.isEmpty()) return;

        // Keep lookup and enumeration in sync without replacing explicit datapack tables.
        LootManagerAccessor access = (LootManagerAccessor) manager;
        Map<LootDataKey<?>, Object> entries = new HashMap<>(access.betterLoot$getEntries());
        ImmutableSetMultimap.Builder<LootDataType<?>, Identifier> ids = ImmutableSetMultimap.builder();
        ids.putAll(access.betterLoot$getIds());
        GENERATED_TABLES.forEach((id, table) -> {
            entries.putIfAbsent(new LootDataKey<>(LootDataType.LOOT_TABLES, id), table);
            ids.put(LootDataType.LOOT_TABLES, id);
        });
        access.betterLoot$setEntries(Map.copyOf(entries));
        access.betterLoot$setIds(ids.build());
    }
}
