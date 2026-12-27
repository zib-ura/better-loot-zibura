package com.zibura.better_loot_zibura.loot.unification;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.conditions.ICondition;

import java.util.Optional;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public record ValidConversionCondition(Identifier source, Identifier target,
                                       Optional<Identifier> container) implements ICondition {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(MOD_ID, "valid_conversion");
    public static final MapCodec<ValidConversionCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    Identifier.CODEC.fieldOf("source").forGetter(ValidConversionCondition::source),
                    Identifier.CODEC.fieldOf("target").forGetter(ValidConversionCondition::target),
                    Identifier.CODEC.optionalFieldOf("container").forGetter(ValidConversionCondition::container)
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
        if (ConvertibleRecipeHandler.container(input) == input) return false;
        if (ConversionBuckets.contains(input)
                && !ItemLookup.isValid(Items.BUCKET)) return false;

        Item required = ConvertibleRecipeHandler.container(output);
        if (required == output || required == Items.AIR) return false;
        if (container.isEmpty()) return required == null;
        return required != null && ItemLookup.findValidItem(container.get().toString()) == required;
    }
}
