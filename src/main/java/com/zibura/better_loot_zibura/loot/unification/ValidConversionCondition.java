package com.zibura.better_loot_zibura.loot.unification;

import com.google.gson.JsonObject;
import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;
import net.minecraft.registry.RegistryWrapper;
import java.util.Optional;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;

import org.jetbrains.annotations.Nullable;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public record ValidConversionCondition(Identifier source, Identifier target, @Nullable Identifier container) implements ResourceCondition {
    public static final ResourceConditionType<ValidConversionCondition> TYPE = ResourceConditionType.create(
            Identifier.of(MOD_ID, "valid_conversion"), RecordCodecBuilder.mapCodec(instance -> instance.group(
                    Identifier.CODEC.fieldOf("source").forGetter(ValidConversionCondition::source),
                    Identifier.CODEC.fieldOf("target").forGetter(ValidConversionCondition::target),
                    Identifier.CODEC.optionalFieldOf("container").forGetter(c -> Optional.ofNullable(c.container()))
            ).apply(instance, (source, target, container) -> new ValidConversionCondition(source, target, container.orElse(null)))));

    @Override
    public ResourceConditionType<?> getType() {
        return TYPE;
    }

    JsonObject toJson() {
        return ResourceCondition.CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow().getAsJsonObject();
    }

    @Override
    public boolean test(RegistryWrapper.WrapperLookup registries) {
        Item input = ItemLookup.findValidItem(source.toString());
        Item output = ItemLookup.findValidItem(target.toString());
        if (input == null || output == null || input == output) return false;
        if (input.getRecipeRemainder() == input || output.getRecipeRemainder() == output) return false;
        if (ConversionBuckets.contains(input) && !ItemLookup.isValid(Items.BUCKET)) return false;

        Item required = requiredContainer(output);
        if (required == null) return container == null;
        return container != null && ItemLookup.findValidItem(container.toString()) == required;
    }

    @Nullable
    static Item requiredContainer(Item output) {
        Item remainder = output.getRecipeRemainder();
        return remainder == null && ConversionBuckets.contains(output) ? Items.BUCKET : remainder;
    }
}
