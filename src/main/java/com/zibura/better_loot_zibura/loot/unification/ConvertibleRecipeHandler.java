package com.zibura.better_loot_zibura.loot.unification;

import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.zibura.better_loot_zibura.better_loot_zibura;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ConvertibleRecipeHandler {

    private ConvertibleRecipeHandler() {
    }

    public static void inject(Map<Identifier, JsonElement> recipes) {
        Map<String, List<String>> convertibleMap =
                ItemUnificationSolver.CONVERTIBLE_MAP;

        if (convertibleMap == null || convertibleMap.isEmpty()) {
            return;
        }

        int generated = 0;

        for (Map.Entry<String, List<String>> entry : convertibleMap.entrySet()) {
            String groupKey = entry.getKey();
            List<String> configuredItems = entry.getValue();

            if (configuredItems == null || configuredItems.isEmpty()) {
                continue;
            }

            List<Item> validItems = findValidItems(configuredItems);

            // 至少两个实际存在的物品才有转换意义
            if (validItems.size() < 2) {
                continue;
            }

            for (Item source : validItems) {
                for (Item target : validItems) {
                    if (source == target) {
                        continue;
                    }

                    Item container = target.getRecipeRemainder();
                    if (container != null && !ItemLookup.isValid(container)) continue;
                    Identifier containerId = container == null ? null : Registries.ITEM.getId(container);
                    if (container != null && containerId == null) continue;

                    Identifier sourceId = Registries.ITEM.getId(source);
                    Identifier targetId = Registries.ITEM.getId(target);

                    Identifier recipeId = createRecipeId(
                            groupKey,
                            sourceId,
                            targetId
                    );

                    /*
                     * 如果 datapack / 其他来源已经存在相同 ID，
                     * 不覆盖。
                     */
                    if (recipes.containsKey(recipeId)) {
                        continue;
                    }

                    recipes.put(
                            recipeId,
                            createRecipeJson(
                                    groupKey,
                                    sourceId,
                                    targetId,
                                    containerId
                            )
                    );

                    generated++;
                }
            }
        }

        if (generated > 0) {
            better_loot_zibura.LOGGER.info(
                    "Injected {} convertible recipes",
                    generated
            );
        }
    }

    private static List<Item> findValidItems(List<String> configuredItems) {
        List<Item> result = new ArrayList<>();
        Set<Item> seen = new HashSet<>();

        for (String rawId : configuredItems) {
            if (rawId == null || rawId.isBlank()) {
                continue;
            }

            Identifier id = Identifier.tryParse(rawId);

            /*
             * ID 本身写错属于数据库错误，所以警告。
             */
            if (id == null) {
                better_loot_zibura.LOGGER.warn(
                        "Invalid convertible item identifier: {}",
                        rawId
                );
                continue;
            }

            /*
             * ID 合法但 Registry 不存在：
             *
             * 很可能只是对应 Mod 没安装。
             * 这是正常情况，静默跳过。
             */
            if (!Registries.ITEM.containsId(id)) {
                continue;
            }

            Item item = Registries.ITEM.get(id);

            if (!ItemLookup.isValid(item)) {
                continue;
            }

            if (seen.add(item)) {
                result.add(item);
            }
        }

        return result;
    }

    private static JsonObject createRecipeJson(
            String groupKey,
            Identifier source,
            Identifier target,
            Identifier containerId
    ) {
        JsonObject recipe = new JsonObject();

        recipe.addProperty(
                "type",
                "minecraft:crafting_shapeless"
        );
        // Match the 1.20.1 Forge recipe book category.
        recipe.addProperty("category", "misc");
        recipe.addProperty("group", "convertible_" + groupKey);

        JsonArray ingredients = new JsonArray();

        JsonObject sourceIngredient = new JsonObject();
        sourceIngredient.addProperty(
                "item",
                source.toString()
        );
        ingredients.add(sourceIngredient);

        if (containerId != null) {
            JsonObject containerIngredient = new JsonObject();
            containerIngredient.addProperty(
                    "item",
                    containerId.toString()
            );
            ingredients.add(containerIngredient);
        }

        recipe.add(
                "ingredients",
                ingredients
        );

        JsonObject result = new JsonObject();
        result.addProperty(
                "id",
                target.toString()
        );
        result.addProperty(
                "count",
                1
        );

        recipe.add(
                "result",
                result
        );

        return recipe;
    }

    private static Identifier createRecipeId(
            String groupKey,
            Identifier source,
            Identifier target
    ) {
        String path =
                "convertible/"
                        + sanitizeGroupKey(groupKey)
                        + "/"
                        + source.getNamespace()
                        + "/"
                        + source.getPath()
                        + "/to/"
                        + target.getNamespace()
                        + "/"
                        + target.getPath();

        return Identifier.of(
                better_loot_zibura.MOD_ID,
                path
        );
    }

    private static String sanitizeGroupKey(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }

        return value
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_.-]", "_");
    }
}