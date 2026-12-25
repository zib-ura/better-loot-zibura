package com.zibura.better_loot_zibura.mixin;

import com.zibura.better_loot_zibura.loot.unification.ConversionBuckets;
import net.minecraft.recipe.Recipe;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.recipe.input.RecipeInput;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Recipe.class)
public interface ConversionBucketMixin {
    @Inject(method = "getRemainder", at = @At("RETURN"), require = 1)
    private void betterLoot$returnBucket(RecipeInput input, CallbackInfoReturnable<DefaultedList<ItemStack>> cir) {
        if (!ConversionBuckets.GROUP.equals(((Recipe<?>) this).getGroup())) return;
        DefaultedList<ItemStack> remaining = cir.getReturnValue();
        for (int slot = 0; slot < remaining.size(); slot++) {
            if (remaining.get(slot).isEmpty() && ConversionBuckets.contains(input.getStackInSlot(slot).getItem())) {
                remaining.set(slot, new ItemStack(Items.BUCKET));
                return;
            }
        }
    }
}
