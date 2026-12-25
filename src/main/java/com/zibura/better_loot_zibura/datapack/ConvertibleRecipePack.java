package com.zibura.better_loot_zibura.datapack;

import com.zibura.better_loot_zibura.loot.unification.ConvertibleRecipeHandler;
import net.minecraft.resource.AbstractFileResourcePack;
import net.minecraft.resource.InputSupplier;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.zibura.better_loot_zibura.better_loot_zibura.MOD_ID;

public final class ConvertibleRecipePack extends AbstractFileResourcePack {
    private static final byte[] META = """
            {"pack":{"pack_format":48,"description":"Better Loot Zibura conversion recipes"}}
            """.getBytes(StandardCharsets.UTF_8);

    // One snapshot per resource manager, populated before the recipe listener scans recipe/.
    private volatile Map<Identifier, byte[]> recipes = Map.of();

    public ConvertibleRecipePack(net.minecraft.resource.ResourcePackInfo info) {
        super(info);
    }

    public int rebuild(Map<String, List<String>> groups) {
        recipes = ConvertibleRecipeHandler.generate(groups);
        return recipes.size();
    }

    @Override
    public Set<String> getNamespaces(ResourceType type) {
        return type == ResourceType.SERVER_DATA ? Set.of(MOD_ID) : Set.of();
    }

    @Override
    public InputSupplier<InputStream> openRoot(String... path) {
        return path.length == 1 && "pack.mcmeta".equals(path[0]) ? () -> new ByteArrayInputStream(META) : null;
    }

    @Override
    public InputSupplier<InputStream> open(ResourceType type, Identifier id) {
        byte[] bytes = type == ResourceType.SERVER_DATA ? recipes.get(id) : null;
        return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
    }

    @Override
    public void findResources(ResourceType type, String namespace, String path, ResultConsumer output) {
        if (type != ResourceType.SERVER_DATA || !MOD_ID.equals(namespace)) return;
        String prefix = path.isEmpty() ? "" : path + "/";
        recipes.forEach((id, bytes) -> {
            if (id.getPath().startsWith(prefix)) output.accept(id, () -> new ByteArrayInputStream(bytes));
        });
    }

    @Override
    public void close() {}
}
