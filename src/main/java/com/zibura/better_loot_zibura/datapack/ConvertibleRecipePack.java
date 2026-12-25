package com.zibura.better_loot_zibura.datapack;

import com.zibura.better_loot_zibura.loot.unification.ConvertibleRecipeHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public final class ConvertibleRecipePack extends AbstractPackResources {
    private static final byte[] META = """
            {"pack":{"pack_format":48,"description":"Better Loot Zibura conversion recipes"}}
            """.getBytes(StandardCharsets.UTF_8);

    // One snapshot per resource manager, populated before the recipe listener scans recipe/.
    private volatile Map<ResourceLocation, byte[]> recipes = Map.of();

    static final class Supplier implements Pack.ResourcesSupplier {
        @Override
        public ConvertibleRecipePack openPrimary(PackLocationInfo info) {
            return new ConvertibleRecipePack(info);
        }

        @Override
        public ConvertibleRecipePack openFull(PackLocationInfo info, Pack.Metadata metadata) {
            return openPrimary(info);
        }
    }

    private ConvertibleRecipePack(PackLocationInfo info) {
        super(info);
    }

    public int rebuild(Map<String, List<String>> groups) {
        recipes = ConvertibleRecipeHandler.generate(groups);
        return recipes.size();
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.SERVER_DATA ? Set.of(MOD_ID) : Set.of();
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        return path.length == 1 && "pack.mcmeta".equals(path[0]) ? () -> new ByteArrayInputStream(META) : null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        byte[] bytes = type == PackType.SERVER_DATA ? recipes.get(id) : null;
        return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != PackType.SERVER_DATA || !MOD_ID.equals(namespace)) return;
        String prefix = path.isEmpty() ? "" : path + "/";
        recipes.forEach((id, bytes) -> {
            if (id.getPath().startsWith(prefix)) output.accept(id, () -> new ByteArrayInputStream(bytes));
        });
    }

    @Override
    public void close() {}
}
