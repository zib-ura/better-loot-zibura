package com.zibura.better_loot_zibura.loot.unification;

import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.zibura.better_loot_zibura.better_loot_zibura;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.core.registries.Registries;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ConvertibleRecipeHandler {
    private ConvertibleRecipeHandler() {}

    public static Map<Identifier, byte[]> generate(Map<String, List<String>> convertibleMap) {
        Map<Identifier, byte[]> result = new LinkedHashMap<>();
        String directory = Registries.elementsDirPath(Registries.RECIPE);
        for (Map.Entry<String, List<String>> entry : convertibleMap.entrySet()) {
            String groupKey = entry.getKey();

            List<Item> validItems =
                    findValidItems(entry.getValue());

            if (validItems.size() < 2) {
                continue;
            }

            for (Item source : validItems) {
                for (Item target : validItems) {
                    if (source == target) {
                        continue;
                    }

                    ItemStackTemplate remainder = target.getCraftingRemainder();
                    Item container = remainder == null ? null : remainder.item().value();
                    if (container == null && ConversionBuckets.contains(target)) container = Items.BUCKET;
                    if (ConversionBuckets.contains(source) && !ItemLookup.isValid(Items.BUCKET)) continue;
                    if (container != null && !ItemLookup.isValid(container)) continue;
                    Identifier containerId = container == null ? null : BuiltInRegistries.ITEM.getKey(container);
                    if (container != null && containerId == null) continue;

                    Identifier sourceId =
                            BuiltInRegistries.ITEM.getKey(source);

                    Identifier targetId =
                            BuiltInRegistries.ITEM.getKey(target);

                    Identifier recipeId =
                            createRecipeId(
                                    groupKey,
                                    sourceId,
                                    targetId
                            );

                    Identifier file = recipeId.withPath(directory + "/" + recipeId.getPath() + ".json");
                    if (result.containsKey(file)) continue;
                    JsonObject json = createRecipeJson(sourceId, targetId, containerId);
                    result.put(file, json.toString().getBytes(StandardCharsets.UTF_8));
                }
            }
        }

        return result;
    }

    private static List<Item> findValidItems(
            List<String> configuredItems
    ) {
        List<Item> result = new ArrayList<>();
        Set<Item> seen = new HashSet<>();

        if (configuredItems == null || configuredItems.isEmpty()) {
            return result;
        }

        for (String rawId : configuredItems) {
            if (rawId == null || rawId.isBlank()) {
                continue;
            }

            Identifier id =
                    Identifier.tryParse(rawId);

            if (id == null) {
                better_loot_zibura.LOGGER.warn(
                        "Invalid convertible item identifier: {}",
                        rawId
                );
                continue;
            }

            if (!BuiltInRegistries.ITEM.containsKey(id)) {
                continue;
            }

            Item item =
                    BuiltInRegistries.ITEM.getValue(id);

            if (!ItemLookup.isValid(item)) {
                continue;
            }

            var remainder = item.getCraftingRemainder();
            if (remainder != null && remainder.item().value() == item) continue;
            if (seen.add(item)) {
                result.add(item);
            }
        }

        return result;
    }

    private static JsonObject createRecipeJson(
            Identifier source,
            Identifier target,
            Identifier containerId
    ) {
        JsonObject recipe = new JsonObject();
        if (ConversionBuckets.containsId(source)) recipe.addProperty("group", ConversionBuckets.GROUP);

        recipe.addProperty(
                "type",
                "minecraft:crafting_shapeless"
        );

        JsonArray ingredients = new JsonArray();

        // Minecraft 26.1.2 ingredients use item ID strings, not {"item": "..."} objects.
        ingredients.add(source.toString());

        if (containerId != null) {
            ingredients.add(containerId.toString());
        }

        recipe.add(
                "ingredients",
                ingredients
        );

        JsonObject result =
                new JsonObject();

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

        return Identifier.fromNamespaceAndPath(
                better_loot_zibura.MOD_ID,
                path
        );
    }

    private static String sanitizeGroupKey(
            String value
    ) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }

        return value
                .toLowerCase(Locale.ROOT)
                .replaceAll(
                        "[^a-z0-9_.-]",
                        "_"
                );
    }
}
