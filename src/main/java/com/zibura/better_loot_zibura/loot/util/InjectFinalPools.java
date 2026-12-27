package com.zibura.better_loot_zibura.loot.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import com.zibura.better_loot_zibura.loot.model.AllLevelModel.GroupDTO;
import com.zibura.better_loot_zibura.loot.model.AllLevelModel.ItemDTO;
import com.zibura.better_loot_zibura.loot.unification.ItemUnificationSolver;
import com.zibura.better_loot_zibura.loot.condition.SynchronizedSlotCondition;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.*;
import net.minecraft.world.level.storage.loot.functions.*;
import net.minecraft.world.level.storage.loot.predicates.*;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import java.util.*;

public final class InjectFinalPools {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final double COMMON_MULTIPLIER = 100000.0;


    private InjectFinalPools() {}


    private record CountRange(int min, int max) {
        static final CountRange DEFAULT = new CountRange(1, 1);

        // Only explicit bounds can invalidate a declaration. Inherited bounds yield.
        CountRange resolve(Integer lower, Integer upper) {
            if ((lower != null && lower < 0) || (upper != null && upper < 0)
                    || (lower != null && upper != null && lower > upper)) {
                return null;
            }
            if (lower == null && upper == null) return this;
            int resolvedMin = lower != null ? lower : min;
            int resolvedMax = upper != null ? upper : max;
            if (resolvedMin > resolvedMax) {
                if (upper == null) resolvedMax = resolvedMin;
                else resolvedMin = Math.min(1, resolvedMax);
            }
            return new CountRange(resolvedMin, resolvedMax);
        }
    }

    public static LootPool buildLootPool(
            List<GroupDTO> configList,
            int minRolls,
            int maxRolls,
            JsonObject conditionJson,
            HolderLookup.Provider registries
    ) {
        return buildLootPool("<unknown>", configList, minRolls, maxRolls, conditionJson, registries);
    }

    static LootPool buildLootPool(
            String tableId,
            List<GroupDTO> configList,
            int minRolls,
            int maxRolls,
            JsonObject conditionJson,
            HolderLookup.Provider registries
    ) {
        if (configList == null || configList.isEmpty()) return null;

        List<GroupDTO> cleanConfig = new ArrayList<>();
        for (GroupDTO group : configList) {
            // Explicit zero/negative weight disables the whole group.
            if (group.groupWeight <= 0.0) continue;
            CountRange groupCount = CountRange.DEFAULT.resolve(group.min, group.max);
            if (groupCount == null) {
                LOGGER.error("Skipping invalid group: table={}, group={}, min={}, max={} (expected 0 <= min <= max)",
                        tableId, group.groupName, group.min, group.max);
                continue;
            }
            GroupDTO cleanGroup = new GroupDTO();
            cleanGroup.groupName = group.groupName != null ? group.groupName : "default";
            cleanGroup.groupWeight = group.groupWeight;
            cleanGroup.min = group.min;
            cleanGroup.max = group.max;
            cleanGroup.damage = group.damage;
            cleanGroup.enchantChance = group.enchantChance;
            cleanGroup.enchantLevels = group.enchantLevels;
            cleanGroup.exactEnchants = group.exactEnchants;
            cleanGroup.enchantRandomly = group.enchantRandomly;
            cleanGroup.potion = group.potion;
            cleanGroup.jsonFunction = group.jsonFunction;
            cleanGroup.conditions = group.conditions != null ? new HashMap<>(group.conditions) : new HashMap<>();

            double totalRatio = 0.0;
            for (ItemDTO rawItem : group.items) {
                // Explicit zero/negative ratio disables the item.
                if (rawItem.ratio <= 0.0) continue;
                CountRange count = groupCount.resolve(rawItem.min, rawItem.max);
                if (count == null) {
                    LOGGER.error("Skipping invalid item: table={}, group={}, item={}, min={}, max={} (expected 0 <= min <= max)",
                            tableId, cleanGroup.groupName, rawItem.id != null ? rawItem.id : rawItem.reference,
                            rawItem.min, rawItem.max);
                    continue;
                }
                ItemDTO item = copyItemConfig(rawItem);
                item.min = count.min();
                item.max = count.max();

                if (item.reference != null && !"reference".equals(item.type)) {
                    String resolvedId = ItemUnificationSolver.resolveReference(item.reference);
                    if (resolvedId == null) continue;
                    item.id = resolvedId;
                }

                if (!"reference".equals(item.type)) item.id = normalizeItemId(item.id);


                // 修复点 2：附魔合法性过滤校验
                List<String> enchantRandomly = item.enchantRandomly != null ? item.enchantRandomly : cleanGroup.enchantRandomly;
                if (enchantRandomly != null && !enchantRandomly.isEmpty()) {
                    List<String> validEnchants =
                            enchantRandomly.stream()
                                    .filter(id ->
                                            isEnchantmentValid(
                                                    id,
                                                    registries
                                            )
                                    )
                                    .toList();
                    if (validEnchants.isEmpty()) continue;
                    item.enchantRandomly = validEnchants;
                }

                String potion = item.potion != null ? item.potion : cleanGroup.potion;
                if (potion != null && !potion.isEmpty()) {
                    if (!isPotionValid(potion)) {
                        continue;
                    }
                    item.potion = potion;
                }

                if (isValidItem(item)) {
                    cleanGroup.items.add(item);
                    totalRatio += item.ratio;
                }
            }

            if (totalRatio > 0) {
                cleanConfig.add(cleanGroup);
            }
        }

        if (cleanConfig.isEmpty()) return null;
        return buildPreparedPool(tableId,
                cleanConfig,
                minRolls,
                maxRolls,
                conditionJson,
                registries
        );
    }

    private static LootPool buildPreparedPool(String tableId,
            List<GroupDTO> cleanConfig,
            int minRolls,
            int maxRolls,
            JsonObject conditionJson,
            HolderLookup.Provider registries
    ) {
        RegistryOps<JsonElement> registryOps =
                RegistryOps.create(
                        JsonOps.INSTANCE,
                        registries
                );

        LootPool.Builder poolBuilder = LootPool.lootPool()
                .setRolls(UniformGenerator.between(minRolls, maxRolls));

        if (conditionJson != null) {
            try {
                applyConditionsToPool(registries, poolBuilder, conditionJson);
            } catch (RuntimeException ex) {
                LOGGER.error("Skipping loot pool for {} with invalid conditions: {}", tableId, conditionJson, ex);
                return null;
            }
        }

        boolean hasEntries = false;
        for (GroupDTO group : cleanConfig) {
            // Normalize weights only after discarding entries with invalid functions.
            var entries = new ArrayList<LootPoolSingletonContainer.Builder<?>>();
            var ratios = new ArrayList<Double>();
            double groupTotalRatio = 0;
            for (ItemDTO item : group.items) {
                double ratio = item.ratio;
                if (!(ratio > 0)) ratio = 1.0;

                LootPoolSingletonContainer.Builder<?> entryBuilder;
                boolean isNormalItem = false;
                boolean isEmptyItem = false;

                if (item.empty || "empty".equals(item.id) || "empty".equals(item.type)) {
                    entryBuilder = EmptyLootItem.emptyItem();
                    isEmptyItem = true;
                } else if ("reference".equals(item.type)) {
                    String refPath = item.reference != null ? item.reference : item.id;

                    Identifier refId =
                            Identifier.tryParse(refPath);

                    if (refId == null) {
                        continue;
                    }

                    ResourceKey<LootTable> refKey =
                            ResourceKey.create(
                                    Registries.LOOT_TABLE,
                                    refId
                            );

                    // The reloadable layer is linked and validated after this event.
                    entryBuilder =
                            NestedLootTable.lootTableReference(refKey);

                } else {
                    entryBuilder = ResolvedItemEntry.item(item.id, item.reference);
                    isNormalItem = true;
                }


                applyItemConditions(entryBuilder, item, group);

                int maxCount = item.max;
                int minCount = item.min;

                if (!isEmptyItem) {
                    entryBuilder.apply(
                            SetItemCountFunction.setCount(
                                    UniformGenerator.between(minCount, maxCount)
                            )
                    );
                }
                if (isNormalItem) {
                    try {
                        applyItemFunctions(entryBuilder, item, group, registries, registryOps);
                    } catch (RuntimeException ex) {
                        LOGGER.error("Skipping item {} in {} with invalid functions", item.id, tableId, ex);
                        continue;
                    }
                }

                entries.add(entryBuilder);
                ratios.add(ratio);
                groupTotalRatio += ratio;
            }
            for (int i = 0; i < entries.size(); i++) {
                int weight = (int) Math.max(1, group.groupWeight * ratios.get(i) * COMMON_MULTIPLIER / groupTotalRatio);
                poolBuilder.add(entries.get(i).setWeight(weight));
                hasEntries = true;
            }
        }

        return hasEntries ? poolBuilder.build() : null;
    }

    private static void applyConditionsToPool(HolderLookup.Provider registries, LootPool.Builder poolBuilder, JsonObject conditionJson) {
        for (String key : conditionJson.keySet()) {
            if (!key.equals("matchTime") && !key.equals("customCondition")) {
                throw new IllegalArgumentException("Unknown pool condition: " + key);
            }
        }
        if (conditionJson.has("matchTime")) {
            JsonArray time = conditionJson.getAsJsonArray("matchTime");
            if (time.size() != 3) throw new IllegalArgumentException("Expected period and two slot bounds");
            poolBuilder.when(SynchronizedSlotCondition.builder(
                    time.get(0).getAsBigDecimal().longValueExact(),
                    time.get(1).getAsBigDecimal().intValueExact(),
                    time.get(2).getAsBigDecimal().intValueExact()));
        }
        if (conditionJson.has("customCondition")) {
            var ops = registries.createSerializationContext(JsonOps.INSTANCE);
            for (JsonElement elem : conditionEntries(conditionJson.get("customCondition"))) {
                LootItemCondition condition = LootItemCondition.DIRECT_CODEC.parse(ops, elem).getOrThrow();
                poolBuilder.when(() -> condition);
            }
        }
    }

    private static Iterable<JsonElement> conditionEntries(JsonElement value) {
        if (!value.isJsonArray()) return List.of(value);
        JsonArray array = value.getAsJsonArray();
        if (array.isEmpty()) throw new IllegalArgumentException("Empty loot condition array");
        return array;
    }

    private static void applyItemConditions(LootPoolEntryContainer.Builder<?> entryBuilder, ItemDTO item, GroupDTO group) {
        if (item.randomChance != null) {
            entryBuilder.when(LootItemRandomChanceCondition.randomChance(item.randomChance.floatValue()));
        }
    }

    private static void applyItemFunctions(
            LootPoolSingletonContainer.Builder<?> entryBuilder,
            ItemDTO item,
            GroupDTO group,
            HolderLookup.Provider registries,
            RegistryOps<JsonElement> registryOps
    ) {
        // 耐久损伤
        JsonElement damageElem = item.damage != null ? item.damage : group.damage;
        if (damageElem != null && !damageElem.isJsonNull()) {
            if (damageElem.isJsonPrimitive() && damageElem.getAsJsonPrimitive().isNumber()) {
                entryBuilder.apply(SetItemDamageFunction.setDamage(
                        ConstantValue.exactly(damageElem.getAsFloat())
                ));
            } else if (damageElem.isJsonArray()) {
                JsonArray dArr = damageElem.getAsJsonArray();

                if (dArr.size() >= 2) {
                    float minD = dArr.get(0).getAsFloat();
                    float maxD = dArr.get(1).getAsFloat();

                    entryBuilder.apply(SetItemDamageFunction.setDamage(
                            UniformGenerator.between(minD, maxD)
                    ));
                } else if (dArr.size() == 1) {
                    entryBuilder.apply(SetItemDamageFunction.setDamage(
                            ConstantValue.exactly(dArr.get(0).getAsFloat())
                    ));
                }
            }
        }

        // 药水
        String potionId = item.potion != null ? item.potion : group.potion;
        if (potionId != null) {
            Identifier potionLoc = Identifier.parse(potionId);
            BuiltInRegistries.POTION.get(potionLoc)
                    .ifPresent(potionHolder ->
                            entryBuilder.apply(SetPotionFunction.setPotion(potionHolder))
                    );
        }

        // 随机附魔等级
        List<Integer> enchantLevels = item.enchantLevels != null ? item.enchantLevels : group.enchantLevels;
        if (enchantLevels != null && enchantLevels.size() >= 2) {
            UniformGenerator levels = UniformGenerator.between(
                    enchantLevels.get(0),
                    enchantLevels.get(1)
            );
            entryBuilder.apply(new EnchantWithLevelsFunction.Builder(levels));
        }

        // 指定候选附魔：直接使用原版 EnchantRandomlyFunction。
        // 原版函数会在目标为 minecraft:book 时自行转换为 enchanted_book。
        List<String> enchantRandomly = item.enchantRandomly != null ? item.enchantRandomly : group.enchantRandomly;
        if (enchantRandomly != null && !enchantRandomly.isEmpty()) {
            var enchantmentGetter = registries.lookupOrThrow(Registries.ENCHANTMENT);

            List<Holder<Enchantment>> enchantments = enchantRandomly.stream()
                    .map(Identifier::tryParse)
                    .filter(Objects::nonNull)
                    .map(id -> ResourceKey.create(Registries.ENCHANTMENT, id))
                    .map(enchantmentGetter::get)
                    .flatMap(Optional::stream)
                    .map(holder -> (Holder<Enchantment>) holder)
                    .toList();

            if (!enchantments.isEmpty()) {
                entryBuilder.apply(
                        EnchantRandomlyFunction.randomEnchantment()
                                .withOneOf(HolderSet.direct(enchantments))
                );
            }
        }

        // 自定义 Function
        JsonElement funcElem = item.jsonFunction != null ? item.jsonFunction : group.jsonFunction;
        if (funcElem == null) return;
        if (funcElem.isJsonArray() && funcElem.getAsJsonArray().isEmpty()) {
            throw new IllegalArgumentException("Empty jsonFunction array");
        }
        Iterable<JsonElement> functions = funcElem.isJsonArray() ? funcElem.getAsJsonArray() : List.of(funcElem);
        for (JsonElement element : functions) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("Expected jsonFunction object: " + element);
            var function = LootItemFunctions.ROOT_CODEC.parse(registryOps, element).getOrThrow();
            entryBuilder.apply(() -> function);
        }
    }

    private static boolean isEnchantmentValid(
            String enchantId,
            HolderLookup.Provider registries
    ) {
        Identifier id = Identifier.tryParse(enchantId);

        if (id == null) {
            return false;
        }

        ResourceKey<Enchantment> key =
                ResourceKey.create(
                        Registries.ENCHANTMENT,
                        id
                );

        return registries.get(key).isPresent();
    }

    private static boolean isPotionValid(String potionId) {
        Identifier rl = Identifier.tryParse(potionId);
        return rl != null && BuiltInRegistries.POTION.containsKey(rl);
    }

    static String normalizeItemId(String id) {
        if (id == null) return null;

        if (FabricLoader.getInstance().isModLoaded("youkaishomecoming") && id.startsWith("youkaisfeasts:")) {
            return "youkaishomecoming:" + id.substring("youkaisfeasts:".length());
        }

        if (FabricLoader.getInstance().isModLoaded("youkaisfeasts") && id.startsWith("youkaishomecoming:")) {
            return "youkaisfeasts:" + id.substring("youkaishomecoming:".length());
        }

        return id;
    }

    private static boolean isValidItem(ItemDTO item) {
        if (item.empty || "empty".equals(item.id) || "empty".equals(item.type)) return true;
        if ("reference".equals(item.type)) return true;
        return ItemLookup.findValidItem(item.id) != null;
    }

    private static ItemDTO copyItemConfig(ItemDTO src) {
        ItemDTO copy = new ItemDTO();
        copy.id = src.id;
        copy.reference = src.reference;
        copy.type = src.type;
        copy.empty = src.empty;
        copy.ratio = src.ratio;
        copy.min = src.min;
        copy.max = src.max;
        copy.damage = src.damage;
        copy.randomChance = src.randomChance;
        copy.enchantLevels = src.enchantLevels;
        copy.exactEnchants = src.exactEnchants;
        copy.enchantRandomly = src.enchantRandomly;
        copy.jsonFunction = src.jsonFunction;
        copy.potion = src.potion;
        copy.conditions = src.conditions != null ? new HashMap<>(src.conditions) : new HashMap<>();
        return copy;
    }
}