package com.zibura.better_loot_zibura.datapack;

import com.zibura.better_loot_zibura.better_loot_zibura;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.resource.DirectoryResourcePack;
import net.minecraft.resource.ResourcePackProfile;
import net.minecraft.resource.ResourcePackSource;
import net.minecraft.resource.ResourceType;
import net.minecraft.text.Text;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Port of Forge AddPackFindersEvent registration.
 * Bundled loot packs use TOP. Generated recipes use BOTTOM to allow world overrides.
 * Resource paths inside the mod are deliberately unchanged: packs/<modid>/.
 */
public final class DatapackLoader {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    private DatapackLoader() {}

    /** Invoked only for VanillaDataPackProvider, never client asset packs. */
    public static void registerPacks(Consumer<ResourcePackProfile> profileAdder) {
        String id = better_loot_zibura.MOD_ID + "/convertible_recipes";
        ResourcePackProfile recipes = ResourcePackProfile.create(
                id, Text.literal("Better Loot Zibura - Conversion Recipes"), true,
                ConvertibleRecipePack::new, ResourceType.SERVER_DATA,
                ResourcePackProfile.InsertionPosition.BOTTOM, ResourcePackSource.BUILTIN);
        if (recipes != null) profileAdder.accept(recipes);

        if (!BetterLootConfig.enableLootAdditionsAndPacks) return;

        Optional<ModContainer> container = FabricLoader.getInstance()
                .getModContainer(better_loot_zibura.MOD_ID);
        if (container.isEmpty()) return;

        Optional<Path> packsPath = container.get().findPath("packs");
        if (packsPath.isEmpty() || !Files.isDirectory(packsPath.get())) return;

        try (var folders = Files.list(packsPath.get())) {
            folders.filter(Files::isDirectory).forEach(root -> {
                String modId = root.getFileName().toString();
                if (("minecraft".equals(modId) || FabricLoader.getInstance().isModLoaded(modId))
                        && Files.isRegularFile(root.resolve("pack.mcmeta"))) {
                    registerPack(profileAdder, modId, root);
                }
            });
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to scan bundled datapacks", ex);
        }
    }

    private static void registerPack(Consumer<ResourcePackProfile> profileAdder,
                                     String packName, Path root) {
        String id = better_loot_zibura.MOD_ID + "/" + packName;
        ResourcePackProfile profile = ResourcePackProfile.create(
                id, Text.literal("Better Loot Zibura - " + packName), true,
                name -> new DirectoryResourcePack(name, root, true),
                ResourceType.SERVER_DATA, ResourcePackProfile.InsertionPosition.TOP,
                ResourcePackSource.BUILTIN
        );
        if (profile != null) {
            profileAdder.accept(profile);
            LOGGER.debug("Registered builtin datapack {} at TOP (required)", id);
        } else {
            LOGGER.warn("Skipping invalid bundled datapack {} at {}", id, root);
        }
    }
}
