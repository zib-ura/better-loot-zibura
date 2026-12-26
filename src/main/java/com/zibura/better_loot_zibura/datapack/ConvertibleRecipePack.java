package com.zibura.better_loot_zibura.datapack;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.AbstractPackMetadataResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public final class ConvertibleRecipePack extends AbstractPackMetadataResources implements PackResources {
    private static final byte[] META = """
            {"pack":{"description":"Better Loot Zibura conversion recipes","min_format":[121,0],"max_format":[121,0]}}
            """.getBytes(StandardCharsets.UTF_8);

    // Each resource manager owns its snapshot, including across failed reloads.
    private volatile Map<Identifier, byte[]> recipes = Map.of();

    private ConvertibleRecipePack(PackLocationInfo info) {
        super(info);
    }

    public static Pack create() {
        var info = new PackLocationInfo(MOD_ID + "/conversion_recipes",
                Component.literal("Better Loot Zibura conversion recipes"), PackSource.BUILT_IN, Optional.empty());
        var supplier = new Pack.ResourcesSupplier() {
            @Override
            public PackMetadataResources openMetadata(PackLocationInfo location) {
                return new ConvertibleRecipePack(location);
            }

            @Override
            public Stream<PackResources> openResources(PackLocationInfo location, Pack.Metadata metadata) {
                return Stream.of(new ConvertibleRecipePack(location));
            }
        };
        return Objects.requireNonNull(Pack.readMetaAndCreate(info, supplier, PackType.SERVER_DATA,
                new PackSelectionConfig(true, Pack.Position.BOTTOM, true)), "Invalid conversion pack metadata");
    }

    public void publish(Map<Identifier, byte[]> next) {
        recipes = Map.copyOf(next);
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
    public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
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
