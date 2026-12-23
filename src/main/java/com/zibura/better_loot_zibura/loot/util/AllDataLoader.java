package com.zibura.better_loot_zibura.loot.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.zibura.better_loot_zibura.loot.SpecificLoot.CarpenterLootGenerator;
import com.zibura.better_loot_zibura.loot.SpecificLoot.ShepherdLootGenerator;
import com.zibura.better_loot_zibura.loot.unification.ConvertibleLootTableGenerator;
import com.zibura.better_loot_zibura.loot.unification.ItemUnificationSolver;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;
import org.slf4j.Logger;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public final class AllDataLoader {

    private static final Logger LOGGER = LogUtils.getLogger();

    private AllDataLoader() {}

    public static void loadAllData() {
        ItemUnificationSolver.clear();
        loadUnifications("better_loot_zibura/item_unifications/convertible", (key, json) ->
                ItemUnificationSolver.parseAndPut(key, json, ItemUnificationSolver.CONVERTIBLE_MAP)
        );
        loadUnifications("better_loot_zibura/item_unifications/inconvertible", (key, json) ->
                ItemUnificationSolver.parseAndPut(key, json, ItemUnificationSolver.INCONVERTIBLE_MAP)
        );
        ItemUnificationSolver.rebuildAllMap();

        ConvertibleLootTableGenerator.rebuildConvertibleLootTables();

        LootEvaluationContext.clear();

        loadJsonsFromAllMods("better_loot_zibura/loot_pools", element -> {
            if (element.isJsonObject()) {
                LootEvaluationContext.registerAll(element.getAsJsonObject());
            }
        });

        CarpenterLootGenerator.initCarpenterTemplates();
        ShepherdLootGenerator.initShepherdTemplates();

        // 清理缓存后先全部收集（后加载覆盖同名 target），最后统一提交生效
        LootBindingLoader.clear();
        loadJsonsFromAllMods("better_loot_zibura/loot_bindings", LootBindingLoader::collectBindings);
    }

    public static void loadUnifications(
            String subFolder,
            BiConsumer<String, JsonObject> consumer
    ) {
        scanJsonFiles(subFolder, (relativePath, jsonElement) -> {
            if (!jsonElement.isJsonObject()) {
                return;
            }

            int slash = relativePath.lastIndexOf('/');
            String fileName = slash >= 0
                    ? relativePath.substring(slash + 1)
                    : relativePath;

            int dot = fileName.lastIndexOf('.');
            if (dot <= 0) {
                return;
            }

            String key = fileName.substring(0, dot);
            consumer.accept(key, jsonElement.getAsJsonObject());
        });
    }

    public static void loadJsonsFromAllMods(
            String subFolder,
            Consumer<JsonElement> jsonConsumer
    ) {
        scanJsonFiles(
                subFolder,
                (relativePath, jsonElement) -> jsonConsumer.accept(jsonElement)
        );
    }

    /**
     * 通用 JSON 扫描与解析入口
     */
    private static void scanJsonFiles(
            String subFolder,
            BiConsumer<String, JsonElement> fileProcessor
    ) {
        String root = "data/" + MOD_ID + "/" + subFolder;

        for (IModFileInfo modInfo : ModList.get().getModFiles()) {
            var modFile = modInfo.getFile();
            var contents = modFile.getContents();

            try {
                contents.visitContent(root, (relativePath, resource) -> {
                    if (!relativePath.endsWith(".json")) {
                        return;
                    }

                    try (var reader = resource.bufferedReader()) {
                        JsonElement jsonElement = JsonParser.parseReader(reader);

                        if (jsonElement != null) {
                            fileProcessor.accept(relativePath, jsonElement);
                        }
                    } catch (Exception e) {
                        LOGGER.error(
                                "Failed to parse JSON file [{}] in mod [{}]",
                                relativePath,
                                modFile.getId(),
                                e
                        );
                    }
                });
            } catch (Exception e) {
                LOGGER.error(
                        "Failed to scan directory [{}] in mod [{}]",
                        root,
                        modFile.getId(),
                        e
                );
            }
        }
    }
}