package com.zibura.better_loot_zibura.loot.unification;

import com.google.gson.JsonObject;
import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.JsonHelper;
import org.jetbrains.annotations.Nullable;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public record ValidConversionCondition(Identifier source, Identifier target, @Nullable Identifier container) {
    public static final Identifier ID = new Identifier(MOD_ID, "valid_conversion");

    JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty(ResourceConditions.CONDITION_ID_KEY, ID.toString());
        json.addProperty("source", source.toString());
        json.addProperty("target", target.toString());
        if (container != null) json.addProperty("container", container.toString());
        return json;
    }

    public static boolean test(JsonObject json) {
        Item input = ItemLookup.findValidItem(JsonHelper.getString(json, "source"));
        Item output = ItemLookup.findValidItem(JsonHelper.getString(json, "target"));
        if (input == null || output == null || input == output) return false;
        if (input.getRecipeRemainder() == input || output.getRecipeRemainder() == output) return false;
        if (ConversionBuckets.contains(input) && !ItemLookup.isValid(Items.BUCKET)) return false;

        Item required = requiredContainer(output);
        if (required == null) return !json.has("container");
        return json.has("container") && ItemLookup.findValidItem(JsonHelper.getString(json, "container")) == required;
    }

    @Nullable
    static Item requiredContainer(Item output) {
        Item remainder = output.getRecipeRemainder();
        return remainder == null && ConversionBuckets.contains(output) ? Items.BUCKET : remainder;
    }
}
