package com.zibura.better_loot_zibura.loot.util;

import com.google.gson.*;
import com.mojang.logging.LogUtils;
import com.zibura.better_loot_zibura.better_loot_zibura;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import com.zibura.better_loot_zibura.loot.model.AllLevelModel.GroupDTO;
import com.zibura.better_loot_zibura.loot.model.AllLevelModel.ItemDTO;
import com.google.gson.reflect.TypeToken;
import java.util.ArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraft.core.RegistryAccess;
import org.slf4j.Logger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class LootBindingLoader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();

    // Published as a single snapshot. Treat contained JsonObjects as read-only.
    private static volatile Map<String, JsonObject> TARGET_BINDINGS = Map.of();

    public static void clear() {
        TARGET_BINDINGS = Map.of();
    }

    public static void replaceBindings(Map<String, JsonObject> compiled) {
        Map<String, JsonObject> next = new LinkedHashMap<>();
        for (Map.Entry<String, JsonObject> entry : compiled.entrySet()) {
            String target = entry.getKey();
            ResourceLocation id = ResourceLocation.tryParse(target);
            if (id == null) throw new IllegalArgumentException("Invalid loot table target: " + target);
            String namespace = id.getNamespace();

            next.put(target, entry.getValue().deepCopy());
        }
        TARGET_BINDINGS = java.util.Collections.unmodifiableMap(next);
    }

    public static void applyBinding(LootTableLoadEvent event) {
        applyBinding(event.getName(), event.getTable());
    }

    /** Called by the Forge event for non-custom tables, or before freeze for custom tables. */
    public static void applyBinding(ResourceLocation name, LootTable table) {
        if (!BetterLootConfig.ENABLE_LOOT_ADDITIONS_AND_PACKS.get()) return;
        if (name == null || table == null) return;
        String target = name.toString();
        JsonObject binding = TARGET_BINDINGS.get(target);
        if (binding == null) return;

        try {
            processTableWeight(name, table, binding);
        } catch (Exception e) {
            LOGGER.error("Error processing loot binding for target {}: {}", target, binding, e);
        }
    }

    private static void processTableWeight(
            ResourceLocation name,
            LootTable table,
            JsonObject bObj
    ) {
        JsonElement config = bObj.get("config");
        if (config == null || !config.isJsonArray()) {
            LOGGER.warn("Expected pre-expanded config array for {}", bObj.get("target"));
            return;
        }
        JsonArray lootArray = config.getAsJsonArray();

        if (lootArray == null || lootArray.isEmpty()) {
            return;
        }

        int totalWeight = 0;

        for (JsonElement lootEntry : lootArray) {
            if (lootEntry.isJsonArray()) {
                int weight = parseWeight(lootEntry.getAsJsonArray());

                if (weight > 0) {
                    totalWeight += weight;
                }
            }
        }

        if (totalWeight <= 0) {
            return;
        }

        int currentOffset = 0;

        for (JsonElement lootEntry : lootArray) {
            if (!lootEntry.isJsonArray()) {
                continue;
            }

            JsonArray lArr = lootEntry.getAsJsonArray();

            if (lArr.isEmpty()) {
                continue;
            }

            int weight = parseWeight(lArr);

            if (weight <= 0) {
                continue;
            }

            int minTime = currentOffset;
            int maxTime = currentOffset + weight - 1;

            currentOffset += weight;

            finalProcessLootContent(
                    name,
                    table,
                    lArr.get(0),
                    totalWeight,
                    minTime,
                    maxTime
            );
        }
    }

    private static void finalProcessLootContent(
            ResourceLocation name,
            LootTable table,
            JsonElement contentElem,
            int totalWeight,
            int minTime,
            int maxTime
    ) {
        if (contentElem == null || !contentElem.isJsonArray()) {
            LOGGER.warn("Expected pre-expanded content array");
            return;
        }
        JsonArray contentArray = contentElem.getAsJsonArray();

        if (contentArray == null) {
            return;
        }

        for (JsonElement subEntry : contentArray) {
            if (!subEntry.isJsonArray()) {
                continue;
            }

            JsonArray cArr = subEntry.getAsJsonArray();

            if (cArr.size() < 3) {
                continue;
            }

            // matchTime belongs to the weighted selection, never to the input pool.
            if (cArr.size() > 3 && (!cArr.get(3).isJsonObject()
                    || cArr.get(3).getAsJsonObject().has("matchTime"))) {
                LOGGER.error("Skipping loot pool for {} with invalid condition object: {}", name, cArr.get(3));
                continue;
            }
            JsonElement groupElem = cArr.get(0);
            int minRolls = cArr.get(1).getAsInt();
            int maxRolls = cArr.get(2).getAsInt();

            JsonObject mergedConditions =
                    mergeTimeConditions(
                            cArr,
                            totalWeight,
                            minTime,
                            maxTime
                    );

            List<GroupDTO> resolvedGroups = parseGroups(groupElem);

            RegistryAccess.Frozen registries = AllDataLoader.getRegistryAccess();
            if (registries == null) {
                LOGGER.warn("Cannot inject loot pool: server registry access unavailable for {}", name);
                continue;
            }
            LootPool pool = InjectFinalPools.buildLootPool(
                    name.toString(), resolvedGroups,
                    minRolls,
                    maxRolls,
                    mergedConditions,
                    registries
            );

            if (pool != null) {
                table.addPool(pool);
            }
        }
    }

    /** Convert fully expanded group objects into DTOs; no registry lookups. */
    private static List<GroupDTO> parseGroups(JsonElement element) {
        if (element == null || !element.isJsonArray()) {
            throw new IllegalArgumentException("Expected expanded group array: " + element);
        }
        List<GroupDTO> result = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            if (!entry.isJsonObject()) {
                throw new IllegalArgumentException("Expected expanded group object: " + entry);
            }
            JsonObject obj = entry.getAsJsonObject();
            GroupDTO group = new GroupDTO();
            group.groupName = obj.has("groupName") ? obj.get("groupName").getAsString() : "default";
            group.groupWeight = obj.has("groupWeight") ? obj.get("groupWeight").getAsDouble() : 1.0;
            if (obj.has("min")) group.min = obj.get("min").getAsInt();
            if (obj.has("max")) group.max = obj.get("max").getAsInt();
            if (obj.has("damage")) group.damage = obj.get("damage");
            if (obj.has("enchantChance")) group.enchantChance = obj.get("enchantChance").getAsDouble();
            if (obj.has("enchantLevels")) group.enchantLevels = GSON.fromJson(obj.get("enchantLevels"), new TypeToken<List<Integer>>() {}.getType());
            if (obj.has("enchantRandomly")) group.enchantRandomly = GSON.fromJson(obj.get("enchantRandomly"), new TypeToken<List<String>>() {}.getType());
            if (obj.has("potion")) group.potion = obj.get("potion").getAsString();
            if (obj.has("jsonFunction")) group.jsonFunction = obj.getAsJsonArray("jsonFunction");
            if (obj.has("exactEnchants")) group.exactEnchants = GSON.fromJson(obj.get("exactEnchants"), new TypeToken<Map<String, Integer>>() {}.getType());
            if (obj.has("nbt") && obj.get("nbt").isJsonObject()) group.nbt = obj.getAsJsonObject("nbt");
            if (obj.has("conditions")) group.conditions = GSON.fromJson(obj.get("conditions"), new TypeToken<Map<String, Object>>() {}.getType());
            if (obj.has("items")) {
                JsonElement items = obj.get("items");
                if (!items.isJsonArray()) throw new IllegalArgumentException("Expected expanded items array: " + items);
                group.items = new ArrayList<>();
                for (JsonElement item : items.getAsJsonArray()) {
                    if (!item.isJsonObject()) throw new IllegalArgumentException("Expected item object: " + item);
                    group.items.add(GSON.fromJson(item, ItemDTO.class));
                }
            }
            result.add(group);
        }
        return result;
    }

    private static JsonObject mergeTimeConditions(JsonArray cArr, int totalWeight, int minTime, int maxTime) {
        JsonArray timeParams = new JsonArray();
        timeParams.add(totalWeight);
        timeParams.add(minTime);
        timeParams.add(maxTime);

        JsonObject mergedConditions = new JsonObject();
        mergedConditions.add("matchTime", timeParams);

        if (cArr.size() > 3) {
            JsonObject extraConditions = cArr.get(3).getAsJsonObject();
            for (Map.Entry<String, JsonElement> prop : extraConditions.entrySet()) {
                mergedConditions.add(prop.getKey(), prop.getValue());
            }
        }
        return mergedConditions;
    }

    private static int parseWeight(JsonArray array) {
        if (array.size() > 1 && array.get(1).isJsonPrimitive() && array.get(1).getAsJsonPrimitive().isNumber()) {
            return array.get(1).getAsInt();
        }
        return 1;
    }
}