package com.zibura.better_loot_zibura.loot.unification;

import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import com.zibura.better_loot_zibura.better_loot_zibura;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapelessRecipe;

import java.util.*;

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

        List<RecipeHolder<?>> newRecipes = new ArrayList<>();

        convertibleMap.forEach((groupKey, itemList) -> {
            if (itemList == null || itemList.isEmpty()) return;

            List<Item> validItems = new ArrayList<>();
            for (String id : itemList) {
                ResourceLocation rl = ResourceLocation.tryParse(id);
                if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
                    Item item = BuiltInRegistries.ITEM.get(rl);
                    if (ItemLookup.isValid(item) && !validItems.contains(item)) {
                        validItems.add(item);
                    }
                }
            }

            if (validItems.size() < 2) return;

            for (Item sourceItem : validItems) {
                for (Item targetItem : validItems) {
                    if (sourceItem == targetItem) continue;

                    ResourceLocation sourceId = BuiltInRegistries.ITEM.getKey(sourceItem);
                    ResourceLocation targetId = BuiltInRegistries.ITEM.getKey(targetItem);
                    if (sourceId == null || targetId == null) continue;

                    ItemStack source = new ItemStack(sourceItem);
                    ItemStack result = new ItemStack(targetItem);
                    if (!ItemLookup.matchesOriginal(source, sourceItem)
                            || !ItemLookup.matchesOriginal(result, targetItem)) continue;

                    NonNullList<Ingredient> ingredients = NonNullList.create();
                    ingredients.add(Ingredient.of(source));
                    boolean returnBucket = needsBucketFallback(source);
                    boolean requireBucket = needsBucketFallback(result);
                    if ((returnBucket || requireBucket)
                            && !ItemLookup.matchesOriginal(new ItemStack(Items.BUCKET), Items.BUCKET)) continue;
                    if (requireBucket) {
                        ingredients.add(Ingredient.of(Items.BUCKET));
                    } else if (result.hasCraftingRemainingItem()) {
                        ItemStack container = result.copy().getCraftingRemainingItem();
                        if (container.isEmpty()) continue;
                        ingredients.add(Ingredient.of(container));
                    }

                    String path = String.format("convertible/%s_from_%s_%s_to_%s_%s",
                            groupKey.toLowerCase(Locale.ROOT),
                            sourceId.getNamespace(), sourceId.getPath(),
                            targetId.getNamespace(), targetId.getPath()
                    );
                    ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(better_loot_zibura.MOD_ID, path);


                    String group = "convertible_" + groupKey;
                    ShapelessRecipe recipe;
                    if (returnBucket) {
                        recipe = new ShapelessRecipe(group, CraftingBookCategory.MISC, result, ingredients) {
                            @Override
                            public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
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
                        recipe = new ShapelessRecipe(group, CraftingBookCategory.MISC, result, ingredients);
                    }

                    newRecipes.add(new RecipeHolder<>(recipeId, recipe));
                }
            }
        });

        if (newRecipes.isEmpty()) {
            return;
        }

        try {
            Map<ResourceLocation, RecipeHolder<?>> combinedRecipes = new HashMap<>();
            for (RecipeHolder<?> existingRecipe : recipeManager.getRecipes()) {
                combinedRecipes.put(existingRecipe.id(), existingRecipe);
            }
            for (RecipeHolder<?> newRecipe : newRecipes) {
                combinedRecipes.put(newRecipe.id(), newRecipe);
            }

            recipeManager.replaceRecipes(combinedRecipes.values());
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(ConvertibleRecipeHandler.class)
                    .error("Failed to register convertible recipes", e);
        }
    }
}
