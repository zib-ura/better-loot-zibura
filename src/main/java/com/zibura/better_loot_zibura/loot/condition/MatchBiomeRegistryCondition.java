package com.zibura.better_loot_zibura.loot.condition;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class MatchBiomeRegistryCondition implements LootItemCondition {
    public static LootItemConditionType TYPE;

    private final List<String> registryKeys;
    private final List<ResourceLocation> biomeIds = new ArrayList<>();
    private final List<TagKey<Biome>> biomeTags = new ArrayList<>();

    public MatchBiomeRegistryCondition(String registryKey) {
        this(List.of(registryKey));
    }

    private MatchBiomeRegistryCondition(List<String> keys) {
        if (keys.isEmpty()) throw new JsonSyntaxException("Empty biome list in registry_key");
        for (String key : keys) {
            ResourceLocation id = ResourceLocation.tryParse(key.startsWith("#") ? key.substring(1) : key);
            if (id == null || id.getPath().isEmpty()) throw new JsonSyntaxException("Invalid biome ID or tag: " + key);
            if (key.startsWith("#")) biomeTags.add(TagKey.create(Registries.BIOME, id));
            else biomeIds.add(id);
        }
        this.registryKeys = List.copyOf(keys);
    }

    public static MatchBiomeRegistryCondition fromKeys(JsonElement keys) {
        if (keys == null) throw new JsonSyntaxException("Missing registry_key");
        List<String> result = new ArrayList<>();
        Iterable<JsonElement> entries = keys.isJsonArray() ? keys.getAsJsonArray() : List.of(keys);
        for (JsonElement entry : entries) {
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                throw new JsonSyntaxException("Expected biome ID or tag in registry_key");
            }
            result.add(entry.getAsString());
        }
        return new MatchBiomeRegistryCondition(result);
    }

    @Override
    public LootItemConditionType getType() {
        return TYPE;
    }

    @Override
    public boolean test(LootContext context) {
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        return origin != null && matches(context.getLevel().getBiome(BlockPos.containing(origin)));
    }

    boolean matches(Holder<Biome> biome) {
        for (ResourceLocation id : biomeIds) if (biome.is(id)) return true;
        for (TagKey<Biome> tag : biomeTags) if (biome.is(tag)) return true;
        return false;
    }

    public static LootItemCondition.Builder matchBiomeRegistry(String registryKey) {
        return () -> new MatchBiomeRegistryCondition(registryKey);
    }

    public static class Serializer implements net.minecraft.world.level.storage.loot.Serializer<MatchBiomeRegistryCondition> {
        @Override
        public void serialize(JsonObject json, MatchBiomeRegistryCondition value, JsonSerializationContext context) {
            if (value.registryKeys.size() == 1) {
                json.addProperty("registry_key", value.registryKeys.get(0));
            } else {
                JsonArray keys = new JsonArray();
                value.registryKeys.forEach(keys::add);
                json.add("registry_key", keys);
            }
        }

        @Override
        public MatchBiomeRegistryCondition deserialize(JsonObject json, JsonDeserializationContext context) {
            return fromKeys(json.get("registry_key"));
        }
    }
}
