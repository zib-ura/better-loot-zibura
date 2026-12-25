package com.zibura.better_loot_zibura.mixin;

import com.zibura.better_loot_zibura.loot.unification.ConvertibleRecipeHandler;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Recipe.class)
public interface ConversionBucketMixin {
    @Inject(method = "getRemainingItems", at = @At("RETURN"))
    private void betterLoot$returnBucket(RecipeInput input, CallbackInfoReturnable<NonNullList<ItemStack>> cir) {
        if (!ConvertibleRecipeHandler.BUCKET_GROUP.equals(((Recipe<?>) this).getGroup())) return;
        NonNullList<ItemStack> remaining = cir.getReturnValue();
        for (int slot = 0; slot < remaining.size(); slot++) {
            if (remaining.get(slot).isEmpty() && ConvertibleRecipeHandler.needsBucketFallback(input.getItem(slot))) {
                remaining.set(slot, new ItemStack(Items.BUCKET));
                return;
            }
        }
    }
}
