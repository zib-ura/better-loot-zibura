package com.zibura.better_loot_zibura.loot.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.zibura.better_loot_zibura.loot.model.AllLevelModel.GroupDTO;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.LootTable;

import org.slf4j.Logger;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class LootBindingLoader {
    private static final Gson GSON = new GsonBuilder().create();
    private static final Logger LOGGER = LogUtils.getLogger();

    // 暂存所有 target 对应的最新绑定配置，按 target 覆盖
    private static final Map<String, JsonObject> TARGET_BINDINGS = new LinkedHashMap<>();

    public static void clear() {
        TARGET_BINDINGS.clear();
    }

    /**
     * 收集阶段：同名 target 会直接 put 覆盖前面的配置
     */
    public static void collectBindings(JsonElement jsonElement) {
        if (jsonElement == null || !jsonElement.isJsonArray()) return;

        for (JsonElement bElem : jsonElement.getAsJsonArray()) {
            if (!bElem.isJsonObject()) continue;
            JsonObject bObj = bElem.getAsJsonObject();
            if (bObj.has("target") && bObj.get("target").isJsonPrimitive()) {
                String target = bObj.get("target").getAsString();
                // 核心：后加载的相同 target 直接覆盖之前的值
                TARGET_BINDINGS.put(target, bObj);
            }
        }
    }

    /**
     * LootTable MODIFY 阶段：只处理当前正在加载的目标表。
     */
    public static void applyBinding(
            Identifier tableId,
            LootTable.Builder tableBuilder,
            HolderLookup.Provider registries
    ) {
        String target = tableId.toString();
        JsonObject binding = TARGET_BINDINGS.get(target);
        if (binding == null) return;

        try {
            int injectedPools = ProcessTableWeight(tableBuilder, registries, target, binding);
            if (injectedPools == 0) {
                LOGGER.warn("[LootTableEmpty] target='{}', injectedPools=0", target);
            }
        } catch (Exception e) {
            LOGGER.error("Error processing loot binding for target {}: {}", target, binding, e);
        }
    }

    private static int ProcessTableWeight(LootTable.Builder tableBuilder, HolderLookup.Provider registries, String target, JsonObject bObj) {
        JsonArray lootArray = LootEvaluationContext.resolveContent(bObj.get("config"));
        if (lootArray == null || lootArray.isEmpty()) return 0;

        int injectedPools = 0;

        // 1. 计算总权重
        int totalWeight = 0;
        for (JsonElement lootEntry : lootArray) {
            if (lootEntry.isJsonArray()) {
                int weight = parseWeight(lootEntry.getAsJsonArray());
                if (weight > 0) totalWeight += weight;
            }
        }

        if (totalWeight <= 0) {
            LOGGER.warn("[LootTableEmpty] target='{}', no positive binding weights", target);
            return 0;
        }

        // 2. 遍历时间片区间
        int currentOffset = 0;
        for (JsonElement lootEntry : lootArray) {
            if (!lootEntry.isJsonArray()) continue;
            JsonArray lArr = lootEntry.getAsJsonArray();
            if (lArr.isEmpty()) continue;

            int weight = parseWeight(lArr);
            if (weight <= 0) continue;

            int minTime = currentOffset;
            int maxTime = currentOffset + weight - 1;
            currentOffset += weight;

            injectedPools += FinalProcessLootContent(tableBuilder, registries, target, lArr.get(0), totalWeight, minTime, maxTime);
        }

        return injectedPools;
    }

    private static int FinalProcessLootContent(LootTable.Builder tableBuilder, HolderLookup.Provider registries, String target, JsonElement contentElem, int totalWeight, int minTime, int maxTime) {
        JsonArray contentArray = LootEvaluationContext.resolveContent(contentElem);
        if (contentArray == null) return 0;

        int injectedPools = 0;

        for (JsonElement subEntry : contentArray) {
            if (!subEntry.isJsonArray()) continue;
            JsonArray cArr = subEntry.getAsJsonArray();
            if (cArr.size() < 3) continue;

            JsonElement groupElem = cArr.get(0);
            int minRolls = cArr.get(1).getAsInt();
            int maxRolls = cArr.get(2).getAsInt();

            JsonObject mergedConditions = MergeTimeConditions(cArr, totalWeight, minTime, maxTime);
            List<GroupDTO> resolvedGroups = LootEvaluationContext.resolveGroupList(groupElem);

            var pool = InjectFinalPools.buildLootPool(
                    target, resolvedGroups, minRolls, maxRolls, mergedConditions, registries);
            if (pool != null) {
                tableBuilder.pool(pool);
                injectedPools++;
            }
        }

        return injectedPools;
    }

    private static JsonObject MergeTimeConditions(JsonArray cArr, int totalWeight, int minTime, int maxTime) {
        JsonArray timeParams = new JsonArray();
        timeParams.add(totalWeight);
        timeParams.add(minTime);
        timeParams.add(maxTime);

        JsonObject mergedConditions = new JsonObject();
        mergedConditions.add("matchTime", timeParams);

        if (cArr.size() > 3 && cArr.get(3).isJsonObject()) {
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