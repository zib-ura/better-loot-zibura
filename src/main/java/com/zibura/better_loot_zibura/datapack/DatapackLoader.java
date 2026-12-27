package com.zibura.better_loot_zibura.datapack;

import com.zibura.better_loot_zibura.better_loot_zibura;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.neoforged.neoforge.resource.JarContentsPackResources;
import net.neoforged.fml.jarcontents.JarContents;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import java.util.Optional;

@EventBusSubscriber(modid = better_loot_zibura.MOD_ID)
public final class DatapackLoader {
    private DatapackLoader() {}

    @SubscribeEvent
    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) return;
        Pack recipes = ConvertibleRecipePack.create();
        if (recipes != null) event.addRepositorySource(consumer -> consumer.accept(recipes));

        if (!BetterLootConfig.ENABLE_LOOT_ADDITIONS_AND_PACKS.get()) return;

        var contents = ModList.get().getModFileById(better_loot_zibura.MOD_ID).getFile().getContents();
        var names = new java.util.TreeSet<String>();
        contents.visitContent((path, resource) -> {
            if (path.matches("packs/[^/]+/pack[.]mcmeta")) names.add(path.split("/")[1]);
        });
        for (String name : names) {
            if ("minecraft".equals(name) || ModList.get().isLoaded(name)) registerPack(event, name, contents);
        }
    }

    private static void registerPack(AddPackFindersEvent event, String packName, JarContents contents) {
        String id = better_loot_zibura.MOD_ID + "/" + packName;
        Pack pack = Pack.readMetaAndCreate(
                new PackLocationInfo(
                        id,
                        Component.literal("Better Loot Zibura - " + packName),
                        PackSource.BUILT_IN,
                        Optional.empty()
                ),
                new JarContentsPackResources.JarContentsResourcesSupplier(contents, "packs/" + packName),
                PackType.SERVER_DATA,
                new PackSelectionConfig(true, Pack.Position.TOP, false)
        );
        if (pack != null) {
            event.addRepositorySource(consumer -> consumer.accept(pack));
        }
    }
}
