package com.zibura.better_loot_zibura.loot.unification;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.conditions.ICondition;

import java.util.Optional;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public record ValidConversionCondition(ResourceLocation source, ResourceLocation target,
                                       Optional<ResourceLocation> container) implements ICondition {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MOD_ID, "valid_conversion");
    public static final MapCodec<ValidConversionCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    ResourceLocation.CODEC.fieldOf("source").forGetter(ValidConversionCondition::source),
                    ResourceLocation.CODEC.fieldOf("target").forGetter(ValidConversionCondition::target),
                    ResourceLocation.CODEC.optionalFieldOf("container").forGetter(ValidConversionCondition::container)
            ).apply(instance, ValidConversionCondition::new));

    @Override
    public MapCodec<ValidConversionCondition> codec() {
        return CODEC;
    }

    @Override
    public boolean test(IContext context) {
        Item input = ItemLookup.findValidItem(source.toString());
        Item output = ItemLookup.findValidItem(target.toString());
        if (input == null || output == null || input == output) return false;
        ItemStack ingredient = new ItemStack(input);
        if (ConvertibleRecipeHandler.container(ingredient) == input) return false;
        if (ConvertibleRecipeHandler.needsBucketFallback(ingredient)
                && !ItemLookup.matchesOriginal(new ItemStack(Items.BUCKET), Items.BUCKET)) return false;

        Item required = ConvertibleRecipeHandler.container(new ItemStack(output));
        if (required == output || required == Items.AIR) return false;
        if (container.isEmpty()) return required == null;
        return required != null && ItemLookup.findValidItem(container.get().toString()) == required;
    }
}
