package com.zibura.better_loot_zibura.mixin;

import com.zibura.better_loot_zibura.loot.unification.ConversionBuckets;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CraftingRecipe.class)
public interface ConversionBucketMixin {
    @Inject(method = "getRemainingItems", at = @At("RETURN"), require = 1)
    private void betterLoot$returnBucket(CraftingInput input, CallbackInfoReturnable<NonNullList<ItemStack>> cir) {
        if (!ConversionBuckets.GROUP.equals(((CraftingRecipe) this).group())) return;
        NonNullList<ItemStack> remaining = cir.getReturnValue();
        for (int slot = 0; slot < remaining.size(); slot++) {
            if (remaining.get(slot).isEmpty() && ConversionBuckets.contains(input.getItem(slot).getItem())) {
                remaining.set(slot, new ItemStack(Items.BUCKET));
                return;
            }
        }
    }
}
