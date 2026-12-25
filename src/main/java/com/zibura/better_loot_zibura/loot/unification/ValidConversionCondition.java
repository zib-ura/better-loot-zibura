package com.zibura.better_loot_zibura.loot.unification;

import com.google.gson.JsonObject;
import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.common.crafting.conditions.IConditionSerializer;
import org.jetbrains.annotations.Nullable;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public record ValidConversionCondition(ResourceLocation source, ResourceLocation target,
                                       @Nullable ResourceLocation container) implements ICondition {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MOD_ID, "valid_conversion");
    public static final Serializer SERIALIZER = new Serializer();

    @Override
    public ResourceLocation getID() {
        return ID;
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
        if (container == null) return required == null;
        return required != null && ItemLookup.findValidItem(container.toString()) == required;
    }

    public static final class Serializer implements IConditionSerializer<ValidConversionCondition> {
        @Override
        public ResourceLocation getID() {
            return ID;
        }

        @Override
        public void write(JsonObject json, ValidConversionCondition value) {
            json.addProperty("source", value.source.toString());
            json.addProperty("target", value.target.toString());
            if (value.container != null) json.addProperty("container", value.container.toString());
        }

        @Override
        public ValidConversionCondition read(JsonObject json) {
            return new ValidConversionCondition(
                    ResourceLocation.parse(GsonHelper.getAsString(json, "source")),
                    ResourceLocation.parse(GsonHelper.getAsString(json, "target")),
                    json.has("container") ? ResourceLocation.parse(GsonHelper.getAsString(json, "container")) : null);
        }
    }
}
