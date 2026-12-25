package com.zibura.better_loot_zibura.loot.unification;

import com.zibura.better_loot_zibura.loot.util.ItemLookup;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.zibura.better_loot_zibura.better_loot_zibura;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.InclusiveRange;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class ConvertibleRecipePack implements PackResources {

    private static final String NAMESPACE = better_loot_zibura.MOD_ID;

    private final PackLocationInfo location = new PackLocationInfo(
            better_loot_zibura.MOD_ID + ":convertible_recipes",
            Component.literal("Better Loot Convertible Recipes"),
            PackSource.BUILT_IN,
            Optional.empty()
    );

    @Override
    public PackLocationInfo location() {
        return location;
    }

    @Override
    public @Nullable IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> @Nullable T getMetadataSection(
            MetadataSectionType<T> metadataSectionType
    ) throws IOException {
        if (metadataSectionType == PackMetadataSection.SERVER_TYPE) {
            PackMetadataSection metadata = new PackMetadataSection(
                    Component.literal("Better Loot Convertible Recipes"),
                    new InclusiveRange<>(
                            PackFormat.of(Integer.MAX_VALUE)
                    )
            );

            return (T) metadata;
        }

        return null;
    }

    @Override
    public @Nullable IoSupplier<InputStream> getResource(
            PackType packType,
            Identifier identifier
    ) {
        if (packType != PackType.SERVER_DATA) {
            return null;
        }

        byte[] data = buildRecipeResources().get(identifier);

        if (data == null) {
            return null;
        }

        return () -> new ByteArrayInputStream(data);
    }

    @Override
    public void listResources(
            PackType packType,
            String namespace,
            String path,
            ResourceOutput output
    ) {
        if (packType != PackType.SERVER_DATA) {
            return;
        }

        if (!NAMESPACE.equals(namespace)) {
            return;
        }

        Map<Identifier, byte[]> recipes = buildRecipeResources();

        recipes.forEach((id, data) -> {
            if (id.getPath().startsWith(path)) {
                output.accept(
                        id,
                        () -> new ByteArrayInputStream(data)
                );
            }
        });
    }

    @Override
    public Set<String> getNamespaces(PackType packType) {
        if (packType == PackType.SERVER_DATA) {
            return Set.of(NAMESPACE);
        }

        return Set.of();
    }

    @Override
    public void close() {
    }

    private static Map<Identifier, byte[]> buildRecipeResources() {
        Map<Identifier, byte[]> recipes = new LinkedHashMap<>();

        if (!BetterLootConfig.ENABLE_CONVERTIBLE_RECIPES.get()) {
            return recipes;
        }

        Map<String, List<String>> convertibleMap =
                ItemUnificationSolver.CONVERTIBLE_MAP;

        if (convertibleMap.isEmpty()) {
            return recipes;
        }

        convertibleMap.forEach((groupKey, itemList) -> {
            if (itemList == null || itemList.isEmpty()) {
                return;
            }

            List<Item> validItems = new ArrayList<>();


            for (String itemId : itemList) {
                Identifier id = Identifier.tryParse(itemId);

                if (id == null) {
                    continue;
                }

                if (!BuiltInRegistries.ITEM.containsKey(id)) {
                    continue;
                }

                Item item = BuiltInRegistries.ITEM.getValue(id);

                if (!ItemLookup.isValid(item)) {
                    continue;
                }

                var remainder = item.getCraftingRemainder();
                if (!remainder.isEmpty() && remainder.getItem() == item) continue;
                if (!validItems.contains(item)) {
                    validItems.add(item);
                }
            }

            if (validItems.size() < 2) {
                return;
            }

            for (Item sourceItem : validItems) {
                for (Item targetItem : validItems) {
                    if (sourceItem == targetItem) {
                        continue;
                    }

                    ItemStack remainder = targetItem.getCraftingRemainder();
                    Item container = remainder.isEmpty() ? null : remainder.getItem();
                    if (container == null && ConversionBuckets.contains(targetItem)) container = Items.BUCKET;
                    if (ConversionBuckets.contains(sourceItem) && !ItemLookup.isValid(Items.BUCKET)) continue;
                    if (container != null && !ItemLookup.isValid(container)) continue;
                    Identifier containerId = container == null ? null : BuiltInRegistries.ITEM.getKey(container);
                    if (container != null && containerId == null) continue;

                    Identifier sourceId =
                            BuiltInRegistries.ITEM.getKey(sourceItem);

                    Identifier targetId =
                            BuiltInRegistries.ITEM.getKey(targetItem);

                    if (sourceId == null || targetId == null) {
                        continue;
                    }

                    /*
                     * SERVER_DATA resource location:
                     *
                     * better_loot_zibura:
                     * recipe/convertible/<name>.json
                     *
                     * RecipeManager 最终得到的 recipe id 为：
                     *
                     * better_loot_zibura:
                     * convertible/<name>
                     */
                    String resourcePath = String.format(
                            Locale.ROOT,
                            "recipe/convertible/%s/%s/%s/to/%s/%s.json",
                            sanitizePathPart(groupKey),
                            sourceId.getNamespace(),
                            sourceId.getPath(),
                            targetId.getNamespace(),
                            targetId.getPath()
                    );

                    Identifier resourceId =
                            Identifier.fromNamespaceAndPath(
                                    NAMESPACE,
                                    resourcePath
                            );

                    recipes.put(
                            resourceId,
                            createRecipeJson(
                                    groupKey,
                                    sourceId,
                                    targetId,
                                    containerId
                            )
                    );
                }
            }
        });

        return recipes;
    }

    private static byte[] createRecipeJson(
            String groupKey,
            Identifier sourceId,
            Identifier targetId,
            Identifier containerId
    ) {
        JsonObject root = new JsonObject();

        root.addProperty(
                "type",
                "minecraft:crafting_shapeless"
        );

        root.addProperty(
                "group",
                ConversionBuckets.containsId(sourceId) ? ConversionBuckets.GROUP : "convertible_" + groupKey
        );

        JsonArray ingredients = new JsonArray();

        ingredients.add(sourceId.toString());

        if (containerId != null) {
            ingredients.add(containerId.toString());
        }

        root.add("ingredients", ingredients);

        JsonObject result = new JsonObject();
        result.addProperty("id", targetId.toString());

        root.add("result", result);

        return root.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String sanitizePathPart(String value) {
        return value
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9._-]", "_");
    }
}
