package com.zibura.better_loot_zibura.loot.unification;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public final class ConvertibleRecipeHandler {
    private ConvertibleRecipeHandler() {}

    public static Map<Identifier, byte[]> generate(Map<String, List<String>> groups) {
        if (!BetterLootConfig.enableRecipes) return Map.of();
        Map<Identifier, byte[]> files = new HashMap<>();
        groups.forEach((group, values) -> {
            // Keep original IDs until Fabric evaluates the resource conditions.
            Map<Identifier, Item> items = new HashMap<>();
            for (String value : values) {
                Identifier id = Identifier.tryParse(value);
                if (id == null || !Registries.ITEM.containsId(id)) continue;
                Item item = Registries.ITEM.get(id);
                if (item != Items.AIR && id.equals(Registries.ITEM.getId(item))
                        && item.getRecipeRemainder() != item) items.put(id, item);
            }
            items.forEach((target, item) -> {
                Item required = ValidConversionCondition.requiredContainer(item);
                Identifier extra = required == null ? null : Registries.ITEM.getId(required);
                if (required == Items.AIR || (required != null && extra == null)) return;

                for (Identifier source : items.keySet()) {
                    if (source.equals(target)) continue;
                    String path = String.format(Locale.ROOT, "recipe/convertible/%s/%s/%s/to/%s/%s.json",
                            group.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_"), source.getNamespace(), source.getPath(),
                            target.getNamespace(), target.getPath());
                    Identifier file = Identifier.of(MOD_ID, path);
                    var condition = new ValidConversionCondition(source, target, extra);
                    String recipeGroup = ConversionBuckets.containsId(source) ? ConversionBuckets.GROUP : "convertible_" + group;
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
        JsonArray conditions = new JsonArray();
        conditions.add(candidate.toJson());
        json.add(ResourceConditions.CONDITIONS_KEY, conditions);
        JsonArray ingredients = new JsonArray();
        ingredients.add(itemJson(candidate.source()));
        if (candidate.container() != null) ingredients.add(itemJson(candidate.container()));
        json.add("ingredients", ingredients);
        JsonObject result = new JsonObject();
        result.addProperty("id", candidate.target().toString());
        result.addProperty("count", 1);
        json.add("result", result);
        return json;
    }

    private static JsonObject itemJson(Identifier id) {
        JsonObject json = new JsonObject();
        json.addProperty("item", id.toString());
        return json;
    }
}
