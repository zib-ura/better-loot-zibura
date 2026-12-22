package com.zibura.better_loot_zibura.loot.unification;

import com.zibura.better_loot_zibura.better_loot_zibura;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

                    boolean sourceHasBottle = hasBottleContainer(sourceItem);
                    boolean targetHasBottle = hasBottleContainer(targetItem);

                    // 瓶装 -> 瓶装不能使用普通 ShapelessRecipe。
                    // source 会返还一个空瓶，而 target 本身已经包含瓶子，
                    // 否则会导致玻璃瓶复制。
                    if (sourceHasBottle && targetHasBottle) {
                        continue;
                    }

                    NonNullList<Ingredient> ingredients = NonNullList.create();
                    ItemStack source = new ItemStack(sourceItem);
                    if (!ItemLookup.matchesOriginal(source, sourceItem)) continue;
                    ingredients.add(Ingredient.of(source));

                    // 无瓶 -> 有瓶：额外消耗一个玻璃瓶防刷
                    if (!sourceHasBottle && targetHasBottle) {
                        ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
                        if (!ItemLookup.matchesOriginal(bottle, Items.GLASS_BOTTLE)) continue;
                        ingredients.add(Ingredient.of(bottle));
                    }

                    // 1.20.1 中 ResourceLocation 构造函数为 new ResourceLocation(namespace, path)
                    ResourceLocation recipeId = fromNamespaceAndPath(
                            better_loot_zibura.MOD_ID,
                            String.format("convertible/%s_from_%s_%s_to_%s_%s",
                                    groupKey.toLowerCase(Locale.ROOT),
                                    sourceId.getNamespace(), sourceId.getPath(),
                                    targetId.getNamespace(), targetId.getPath())
                    );
                    ItemStack result = new ItemStack(targetItem, 1);
                    if (!ItemLookup.matchesOriginal(result, targetItem)) continue;

                    // 1.20.1 ShapelessRecipe
                    ShapelessRecipe recipe = new ShapelessRecipe(
                            recipeId,
                            "convertible_" + groupKey,
                            CraftingBookCategory.MISC,
                            result,
                            ingredients
                    );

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

    private static boolean hasBottleContainer(Item item) {
        ItemStack remaining = item.getCraftingRemainingItem(new ItemStack(item));
        return ItemLookup.matchesOriginal(remaining, Items.GLASS_BOTTLE);
    }
}
