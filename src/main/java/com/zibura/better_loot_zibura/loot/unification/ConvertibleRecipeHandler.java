package com.zibura.better_loot_zibura.loot.unification;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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
    public static final String BUCKET_GROUP = MOD_ID + ":bucket_conversion";

    private ConvertibleRecipeHandler() {}

    // These vanilla buckets return a bucket on use, but declare no crafting remainder.
    public static boolean needsBucketFallback(ItemStack stack) {
        return specialBucket(stack.getItem()) && !stack.hasCraftingRemainingItem();
    }

    private static boolean specialBucket(Item item) {
        return (item == Items.POWDER_SNOW_BUCKET || item == Items.COD_BUCKET
                || item == Items.SALMON_BUCKET || item == Items.PUFFERFISH_BUCKET
                || item == Items.TROPICAL_FISH_BUCKET || item == Items.AXOLOTL_BUCKET
                || item == Items.TADPOLE_BUCKET);
    }

    // null means no container. AIR marks an invalid declared remainder.
    static Item container(ItemStack result) {
        if (!result.hasCraftingRemainingItem()) return specialBucket(result.getItem()) ? Items.BUCKET : null;
        ItemStack remainder = result.copy().getCraftingRemainingItem();
        return remainder.isEmpty() ? Items.AIR : remainder.getItem();
    }

    public static Map<ResourceLocation, byte[]> generate(Map<String, List<String>> groups) {
        if (!BetterLootConfig.ENABLE_CONVERTIBLE_RECIPES.get()) return Map.of();
        Map<ResourceLocation, byte[]> files = new HashMap<>();
        groups.forEach((group, values) -> {
            Map<ResourceLocation, Item> items = new HashMap<>();
            for (String value : values) {
                ResourceLocation id = ResourceLocation.tryParse(value);
                if (id == null) continue;
                Item item = BuiltInRegistries.ITEM.get(id);
                if (item != null && item != Items.AIR && id.equals(BuiltInRegistries.ITEM.getKey(item))) {
                    items.put(id, item);
                }
            }
            // Exclude reusable ingredients from both directions before pairing.
            Map<ResourceLocation, Item> containers = new HashMap<>();
            items.entrySet().removeIf(entry -> {
                Item item = entry.getValue();
                // OEI may still hold the previous reload's mappings. Keep the original IDs.
                ItemStack stack = new ItemStack(item);
                Item required = ItemLookup.matchesOriginal(stack, item) ? container(stack)
                        : specialBucket(item) ? Items.BUCKET : item.getCraftingRemainingItem();
                if (required == item) return true;
                containers.put(entry.getKey(), required);
                return false;
            });
            items.forEach((target, item) -> {
                Item required = containers.get(target);
                ResourceLocation extra = required == null ? null : BuiltInRegistries.ITEM.getKey(required);
                if (required == Items.AIR || (required != null && extra == null)) return;

                for (ResourceLocation source : items.keySet()) {
                    if (source.equals(target)) continue;
                    String path = String.format(Locale.ROOT, "recipe/convertible/%s/%s/%s/to/%s/%s.json",
                            group.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_"), source.getNamespace(), source.getPath(),
                            target.getNamespace(), target.getPath());
                    ResourceLocation file = ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
                    var condition = new ValidConversionCondition(source, target, Optional.ofNullable(extra));
                    String recipeGroup = specialBucket(items.get(source)) ? BUCKET_GROUP : "convertible_" + group;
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
        ingredients.add(itemJson(candidate.source()));
        candidate.container().ifPresent(id -> ingredients.add(itemJson(id)));
        json.add("ingredients", ingredients);
        JsonObject result = new JsonObject();
        result.addProperty("id", candidate.target().toString());
        result.addProperty("count", 1);
        json.add("result", result);
        return json;
    }

    private static JsonObject itemJson(ResourceLocation id) {
        JsonObject json = new JsonObject();
        json.addProperty("item", id.toString());
        return json;
    }
}
