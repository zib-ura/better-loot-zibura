package com.zibura.better_loot_zibura.loot.unification;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.conditions.ICondition;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public final class ConvertibleRecipeHandler {
    private ConvertibleRecipeHandler() {}

    static Item container(Item item) {
        var remainder = item.getCraftingRemainder();
        return remainder == null ? (ConversionBuckets.contains(item) ? Items.BUCKET : null) : remainder.item().value();
    }

    public static Map<Identifier, byte[]> generate(Map<String, List<String>> groups) {
        if (!BetterLootConfig.ENABLE_CONVERTIBLE_RECIPES.get()) return Map.of();
        Map<Identifier, byte[]> files = new HashMap<>();
        groups.forEach((group, values) -> {
            Map<Identifier, Item> items = new HashMap<>();
            for (String value : values) {
                Identifier id = Identifier.tryParse(value);
                if (id == null) continue;
                Item item = BuiltInRegistries.ITEM.getValue(id);
                if (item != null && item != Items.AIR && id.equals(BuiltInRegistries.ITEM.getKey(item))) {
                    items.put(id, item);
                }
            }
            // Exclude reusable ingredients from both directions before pairing.
            Map<Identifier, Item> containers = new HashMap<>();
            items.entrySet().removeIf(entry -> {
                Item item = entry.getValue();
                // OEI may still hold the previous reload's mappings. Keep the original IDs.
                Item required = container(item);
                if (required == item) return true;
                containers.put(entry.getKey(), required);
                return false;
            });
            items.forEach((target, item) -> {
                Item required = containers.get(target);
                Identifier extra = required == null ? null : BuiltInRegistries.ITEM.getKey(required);
                if (required == Items.AIR || (required != null && extra == null)) return;

                for (Identifier source : items.keySet()) {
                    if (source.equals(target)) continue;
                    String path = String.format(Locale.ROOT, "recipe/convertible/%s/%s/%s/to/%s/%s.json",
                            group.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_"), source.getNamespace(), source.getPath(),
                            target.getNamespace(), target.getPath());
                    Identifier file = Identifier.fromNamespaceAndPath(MOD_ID, path);
                    var condition = new ValidConversionCondition(source, target, Optional.ofNullable(extra));
                    String recipeGroup = ConversionBuckets.contains(items.get(source)) ? ConversionBuckets.GROUP : "convertible_" + group;
                    files.put(file, recipe(recipeGroup, condition).toString().getBytes(StandardCharsets.UTF_8));
                }
            });
        });
        return Map.copyOf(files);
    }

    static JsonObject recipe(String group, ValidConversionCondition candidate) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:crafting_shapeless");
        json.addProperty("group", group);
        json.addProperty("category", "misc");
        ICondition.writeConditions(JsonOps.INSTANCE, json, List.of(candidate));
        JsonArray ingredients = new JsonArray();
        ingredients.add(candidate.source().toString());
        candidate.container().ifPresent(id -> ingredients.add(id.toString()));
        json.add("ingredients", ingredients);
        JsonObject result = new JsonObject();
        result.addProperty("id", candidate.target().toString());
        result.addProperty("count", 1);
        json.add("result", result);
        return json;
    }

}
