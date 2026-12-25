package com.zibura.better_loot_zibura.loot.unification;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public final class ConvertibleRecipeHandler {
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

    public static Map<ResourceLocation, byte[]> generate() {
        if (!BetterLootConfig.ENABLE_CONVERTIBLE_RECIPES.get()) return Map.of();
        Map<ResourceLocation, byte[]> files = new HashMap<>();
        ItemUnificationSolver.CONVERTIBLE_MAP.forEach((group, values) -> {
            Map<ResourceLocation, Item> items = new HashMap<>();
            for (String value : values) {
                ResourceLocation id = ResourceLocation.tryParse(value);
                if (id == null) continue;
                Item item = ForgeRegistries.ITEMS.getValue(id);
                if (item != null && item != Items.AIR && id.equals(ForgeRegistries.ITEMS.getKey(item))) {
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
                ResourceLocation extra = required == null ? null : ForgeRegistries.ITEMS.getKey(required);
                if (required == Items.AIR || (required != null && extra == null)) return;

                for (ResourceLocation source : items.keySet()) {
                    if (source.equals(target)) continue;
                    String path = String.format(Locale.ROOT, "recipes/convertible/%s/%s/%s/to/%s/%s.json",
                            group.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_"), source.getNamespace(), source.getPath(),
                            target.getNamespace(), target.getPath());
                    ResourceLocation file = ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
                    var condition = new ValidConversionCondition(source, target, extra);
                    files.put(file, recipe(group, condition).toString().getBytes(StandardCharsets.UTF_8));
                }
            });
        });
        return Map.copyOf(files);
    }

    static JsonObject recipe(String group, ValidConversionCondition candidate) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:crafting_shapeless");
        json.addProperty("group", "convertible_" + group);
        json.addProperty("category", "misc");
        JsonArray conditions = new JsonArray();
        conditions.add(ValidConversionCondition.SERIALIZER.getJson(candidate));
        json.add("conditions", conditions);
        JsonArray ingredients = new JsonArray();
        ingredients.add(itemJson(candidate.source()));
        if (candidate.container() != null) ingredients.add(itemJson(candidate.container()));
        json.add("ingredients", ingredients);
        JsonObject result = itemJson(candidate.target());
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
