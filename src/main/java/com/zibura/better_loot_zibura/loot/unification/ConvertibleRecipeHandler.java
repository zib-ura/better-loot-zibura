package com.zibura.better_loot_zibura.loot.unification;

import com.zibura.better_loot_zibura.better_loot_zibura;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;

import static net.minecraft.resources.ResourceLocation.fromNamespaceAndPath;

public final class ConvertibleRecipeHandler {

    private ConvertibleRecipeHandler() {}

    // These vanilla buckets return a bucket on use, but declare no crafting remainder.
    private static boolean needsBucketFallback(ItemStack stack) {
        Item item = stack.getItem();
        return (item == Items.POWDER_SNOW_BUCKET || item == Items.COD_BUCKET
                || item == Items.SALMON_BUCKET || item == Items.PUFFERFISH_BUCKET
                || item == Items.TROPICAL_FISH_BUCKET || item == Items.AXOLOTL_BUCKET
                || item == Items.TADPOLE_BUCKET) && !stack.hasCraftingRemainingItem();
    }

    public static void injectConvertibleRecipes(RecipeManager recipeManager) {
        if (!BetterLootConfig.ENABLE_CONVERTIBLE_RECIPES.get() || recipeManager == null) {
            return;
        }

        Map<String, List<String>> convertibleMap = ItemUnificationSolver.CONVERTIBLE_MAP;
        if (convertibleMap.isEmpty()) {
            return;
        }

        List<Recipe<?>> newRecipes = new ArrayList<>();

        convertibleMap.forEach((groupKey, itemList) -> {
            if (itemList == null || itemList.isEmpty()) return;

            List<Item> validItems = new ArrayList<>();
            for (String id : itemList) {
                Item item = ItemLookup.findValidItem(id);
                if (item != null && !validItems.contains(item)) {
                    validItems.add(item);
                }
            }

            if (validItems.size() < 2) return;

            for (Item sourceItem : validItems) {
                for (Item targetItem : validItems) {
                    if (sourceItem == targetItem) continue;

                    ResourceLocation sourceId = ForgeRegistries.ITEMS.getKey(sourceItem);
                    ResourceLocation targetId = ForgeRegistries.ITEMS.getKey(targetItem);
                    if (sourceId == null || targetId == null) continue;

                    ItemStack result = new ItemStack(targetItem, 1);
                    if (!ItemLookup.matchesOriginal(result, targetItem)) continue;

                    NonNullList<Ingredient> ingredients = NonNullList.create();
                    ItemStack source = new ItemStack(sourceItem);
                    if (!ItemLookup.matchesOriginal(source, sourceItem)) continue;
                    ingredients.add(Ingredient.of(source));

                    // 优先使用原生合成余物，仅为未声明余物的原版特殊桶补齐消耗和返还。
                    boolean returnBucket = needsBucketFallback(source);
                    boolean requireBucket = needsBucketFallback(result);
                    if ((returnBucket || requireBucket)
                            && !ItemLookup.matchesOriginal(new ItemStack(Items.BUCKET), Items.BUCKET)) continue;
                    if (requireBucket) {
                        ingredients.add(Ingredient.of(Items.BUCKET));
                    } else if (result.hasCraftingRemainingItem()) {
                        ItemStack container = result.copy().getCraftingRemainingItem();
                        // 已声明容器却拿到空堆时跳过整条配方，避免产生空原料。
                        if (container.isEmpty()) continue;
                        ingredients.add(Ingredient.of(container));
                    }

                    ResourceLocation recipeId = fromNamespaceAndPath(
                            better_loot_zibura.MOD_ID,
                            String.format("convertible/%s_from_%s_%s_to_%s_%s",
                                    groupKey.toLowerCase(Locale.ROOT),
                                    sourceId.getNamespace(), sourceId.getPath(),
                                    targetId.getNamespace(), targetId.getPath())
                    );
                    String group = "convertible_" + groupKey;
                    ShapelessRecipe recipe;
                    if (returnBucket) {
                        recipe = new ShapelessRecipe(recipeId, group, CraftingBookCategory.MISC, result, ingredients) {
                            @Override
                            public NonNullList<ItemStack> getRemainingItems(CraftingContainer input) {
                                NonNullList<ItemStack> remaining = super.getRemainingItems(input);
                                for (int slot = 0; slot < remaining.size(); slot++) {
                                    ItemStack actual = input.getItem(slot);
                                    if (actual.getItem() == sourceItem && remaining.get(slot).isEmpty()
                                            && needsBucketFallback(actual)) {
                                        remaining.set(slot, new ItemStack(Items.BUCKET));
                                        break;
                                    }
                                }
                                return remaining;
                            }
                        };
                    } else {
                        recipe = new ShapelessRecipe(recipeId, group, CraftingBookCategory.MISC, result, ingredients);
                    }

                    newRecipes.add(recipe);
                }
            }
        });

        if (newRecipes.isEmpty()) {
            return;
        }

        try {
            Map<ResourceLocation, Recipe<?>> combinedRecipes = new HashMap<>();
            for (Recipe<?> existingRecipe : recipeManager.getRecipes()) {
                combinedRecipes.put(existingRecipe.getId(), existingRecipe);
            }
            for (Recipe<?> newRecipe : newRecipes) {
                combinedRecipes.put(newRecipe.getId(), newRecipe);
            }

            recipeManager.replaceRecipes(combinedRecipes.values());
        } catch (Exception e) {
            com.mojang.logging.LogUtils.getLogger().error("[BetterLoot] Failed to register convertible recipes", e);
        }
    }
}
