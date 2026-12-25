package com.zibura.better_loot_zibura.loot.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.zibura.better_loot_zibura.datapack.ConvertibleRecipePack;
import com.zibura.better_loot_zibura.loot.unification.ItemUnificationSolver;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class AllDataLoader {

    private static final Logger LOGGER = LogUtils.getLogger();

    private AllDataLoader() {}

    /** Compile first; publish bindings only after the whole compilation succeeds. */
    public static void loadAllData(ResourceManager manager) {
        try {
            JsonObject registry = new JsonObject();
            scanJsonFiles(manager, "better_loot_zibura/loot_pools", (id, element) -> {
                if (!element.isJsonObject()) {
                    throw new IllegalArgumentException("Expected pool registry object: " + id);
                }
                for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                    // Temporary policy: later scanned entries replace earlier ones.
                    registry.add(entry.getKey(), entry.getValue().deepCopy());
                }
            });

            // Expand explicit recursive output templates before matrix compilation.
            JsonObject expandedTemplates = LootRecursiveTemplateExpander.expand(registry);
            JsonObject expandedMatrices = LootMatrixExpander.expand(expandedTemplates);
            LOGGER.debug("[BetterLoot] Expanded {} raw loot pool keys to {} keys", registry.size(), expandedMatrices.size());
            // Keep the 1.21.1 generated-template stage without modifying the copied resolver.
            JsonObject merged = expandedMatrices.deepCopy();
//            JsonObject generated = LootTemplateGenerator.generateAll(merged);
//            for (Map.Entry<String, JsonElement> entry : generated.entrySet()) {
//                merged.add(entry.getKey(), entry.getValue());
//            }
            LootReferenceResolver resolver = new LootReferenceResolver(merged);
            Map<String, JsonObject> compiled = new LinkedHashMap<>();
            scanJsonFiles(manager, "better_loot_zibura/loot_bindings", (id, element) -> {
                JsonArray expanded;
                try {
                    expanded = resolver.link(element);
                } catch (IllegalArgumentException ex) {
                    LOGGER.error("[BetterLoot] Compilation error in binding {}. Available raw pool keys ({}): {}",
                            id, registry.size(), registry.keySet(), ex);
                    throw ex;
                }
                for (JsonElement entry : expanded) {
                    JsonObject binding = entry.getAsJsonObject();
                    JsonElement targetElement = binding.get("target");
                    if (targetElement == null || !targetElement.isJsonPrimitive()
                            || !targetElement.getAsJsonPrimitive().isString()) {
                        throw new IllegalArgumentException("Invalid target in " + id);
                    }
                    compiled.put(targetElement.getAsString(), binding);
                }
            });

            Map<String, List<String>> convertible = new LinkedHashMap<>();
            Map<String, List<String>> inconvertible = new LinkedHashMap<>();
            loadUnifications(manager, "better_loot_zibura/item_unifications/convertible",
                    (key, json) -> ItemUnificationSolver.parseAndPut(key, json, convertible));
            loadUnifications(manager, "better_loot_zibura/item_unifications/inconvertible",
                    (key, json) -> ItemUnificationSolver.parseAndPut(key, json, inconvertible));
            manager.listPacks().filter(ConvertibleRecipePack.class::isInstance)
                    .map(ConvertibleRecipePack.class::cast).findFirst()
                    .ifPresentOrElse(pack -> LOGGER.info("[BetterLoot] Prepared {} conversion candidates",
                                    pack.rebuild(convertible)),
                            () -> LOGGER.warn("[BetterLoot] Conversion recipe pack missing"));

            // Publish only after reading both groups and preparing this manager's recipes.
            LootBindingLoader.replaceBindings(compiled);
            ItemUnificationSolver.clear();
            ItemUnificationSolver.CONVERTIBLE_MAP.putAll(convertible);
            ItemUnificationSolver.INCONVERTIBLE_MAP.putAll(inconvertible);
            ItemUnificationSolver.rebuildAllMap();
            LOGGER.info("[BetterLoot] Loaded {} raw loot pool keys and compiled {} loot bindings",
                    registry.size(), compiled.size());
        } catch (Exception ex) {
            LOGGER.error("[BetterLoot] Loot compilation failed; previous bindings retained", ex);
            // Intentionally fail reload rather than silently loading an inconsistent snapshot.
            throw new IllegalStateException("BetterLoot loot compilation failed", ex);
        }
    }

    public static void loadUnifications(
            ResourceManager manager,
            String subFolder,
            BiConsumer<String, JsonObject> consumer
    ) {
        scanJsonFiles(manager, subFolder, (id, jsonElement) -> {
            if (jsonElement.isJsonObject()) {
                String path = id.getPath();
                String fileName = path.substring(path.lastIndexOf('/') + 1);
                String key = fileName.substring(0, fileName.length() - 5);

                consumer.accept(key, jsonElement.getAsJsonObject());
            }
        });
    }

    public static void loadJsonsFromAllMods(
            ResourceManager manager,
            String subFolder,
            Consumer<JsonElement> jsonConsumer
    ) {
        scanJsonFiles(
                manager,
                subFolder,
                (id, jsonElement) -> jsonConsumer.accept(jsonElement)
        );
    }

    private static void scanJsonFiles(
            ResourceManager manager,
            String subFolder,
            BiConsumer<ResourceLocation, JsonElement> fileProcessor
    ) {
        Map<ResourceLocation, Resource> resources =
                manager.listResources(
                        subFolder,
                        id -> id.getPath().endsWith(".json")
                );

        LOGGER.debug("[BetterLoot] Scanning {}: {} JSON resources", subFolder, resources.size());
        resources.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    ResourceLocation id = entry.getKey();

                    try (Reader reader = entry.getValue().openAsReader()) {
                        JsonElement jsonElement = JsonParser.parseReader(reader);

                        if (jsonElement != null) {
                            fileProcessor.accept(id, jsonElement);
                        }
                    } catch (Exception e) {
                        LOGGER.error(
                                "[BetterLoot] Failed to load JSON: {}",
                                id,
                                e
                        );
                        throw new IllegalStateException("Failed to load resource " + id, e);
                    }
                });
    }
}