package com.zibura.better_loot_zibura.mixin;

import com.zibura.better_loot_zibura.loot.unification.BucketConversionRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

@Mixin(ShapelessRecipe.Serializer.class)
public abstract class ConversionBucketMixin {
    @Inject(method = {
            "fromJson(Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonObject;)Lnet/minecraft/world/item/crafting/ShapelessRecipe;",
            "fromNetwork(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/network/FriendlyByteBuf;)Lnet/minecraft/world/item/crafting/ShapelessRecipe;"
    }, at = @At("RETURN"), cancellable = true)
    private void betterLoot$returnBucket(CallbackInfoReturnable<ShapelessRecipe> cir) {
        ShapelessRecipe recipe = cir.getReturnValue();
        if (recipe != null && MOD_ID.equals(recipe.getId().getNamespace())
                && recipe.getId().getPath().startsWith("convertible/")
                && recipe.getGroup().startsWith("convertible_")) {
            cir.setReturnValue(new BucketConversionRecipe(recipe));
        }
    }
}
