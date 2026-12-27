import com.google.gson.JsonParser;
import com.zibura.better_loot_zibura.config.BetterLootConfig;
import com.zibura.better_loot_zibura.datapack.ConvertibleRecipePack;
import com.zibura.better_loot_zibura.loot.unification.*;
import com.zibura.better_loot_zibura.loot.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import java.nio.file.*;
import java.util.*;

public class RuntimeCheck {
    static MultiPackResourceManager manager(Path root) {
        var location = new PackLocationInfo("probe", Component.literal("probe"), PackSource.BUILT_IN, Optional.empty());
        return new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(ConvertibleRecipePack.create().open(), new PathPackResources(location, root)));
    }

    static Map<?, ?> bindings() throws Exception {
        var field = LootBindingLoader.class.getDeclaredField("TARGET_BINDINGS");
        field.setAccessible(true);
        return (Map<?, ?>) field.get(null);
    }

    static CraftingInput grid(String... names) {
        List<ItemStack> stacks = new ArrayList<>();
        for (String name : names) {
            var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(name));
            assert item != null && item != Items.AIR : name;
            stacks.add(new ItemStack(item));
        }
        return CraftingInput.of(stacks.size(), 1, stacks);
    }

    static void pair(String from, String to, String container, boolean special) {
        var files = ConvertibleRecipeHandler.generate(Map.of("probe", List.of("minecraft:" + from, "minecraft:" + to)));
        assert files.size() == 2 : files.keySet();
        int matches = 0;
        var input = container == null ? grid(from) : grid(from, container);
        for (byte[] bytes : files.values()) {
            var json = JsonParser.parseString(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
            var ops = ConditionCheck.regs.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
            var recipe = (CraftingRecipe) Recipe.CODEC.parse(ops, json).getOrThrow();
            if (!recipe.matches(input, null)) continue;
            matches++;
            var output = recipe.assemble(input);
            assert output.getItem() == BuiltInRegistries.ITEM.getValue(Identifier.parse(to)) && output.getCount() == 1 : to;
            if (container != null) {
                assert !recipe.matches(grid(from), null) : "missing container " + to;
                assert !recipe.matches(grid(from, "bowl"), null) : "wrong container " + to;
            }
            if (special) assert ConversionBuckets.GROUP.equals(recipe.group()) : from;
        }
        assert matches == 1 : from + " -> " + to;
    }

    static void recipes(String version) {
        pair("apple", "milk_bucket", "bucket", false);
        pair("milk_bucket", "apple", null, false);
        pair("honey_bottle", "water_bucket", "bucket", false);
        pair("water_bucket", "honey_bottle", "glass_bottle", false);
        pair("lava_bucket", "powder_snow_bucket", "bucket", false);
        pair("powder_snow_bucket", "lava_bucket", "bucket", true);
        var buckets = new ArrayList<>(List.of("powder_snow", "cod", "salmon", "pufferfish", "tropical_fish", "axolotl", "tadpole"));
        if (version.equals("26.2")) buckets.add("sulfur_cube");
        for (String type : buckets) {
            pair("apple", type + "_bucket", "bucket", false);
            pair(type + "_bucket", "apple", null, true);
        }
    }

    static void reload() throws Exception {
        var root = Files.createDirectories(Path.of("probe"));
        var data = root.resolve("data/better_loot_zibura/better_loot_zibura");
        var group = data.resolve("item_unifications/convertible/probe.json");
        Files.createDirectories(group.getParent());
        Files.writeString(group, "{values:['minecraft:apple','minecraft:stick','minecraft:carrot']}");
        try (var rm = manager(root)) {
            for (int i = 0; i < 10; i++) {
                AllDataLoader.loadAllData(rm);
                assert rm.listResources("recipe", id -> true).size() == 6;
            }
            var previous = bindings();
            var id = rm.listResources("recipe", key -> true).keySet().iterator().next();
            var file = root.resolve("data/" + id.getNamespace() + "/" + id.getPath());
            Files.createDirectories(file.getParent());
            Files.writeString(file, "override");
            assert rm.getResourceStack(id).size() == 2;
            try (var reader = rm.getResource(id).orElseThrow().openAsReader()) {
                assert reader.readLine().equals("override");
            }
            Files.delete(file);
            assert rm.getResourceStack(id).size() == 1;
            Files.writeString(group, "{values:['minecraft:stick','minecraft:carrot']}");
            var invalid = data.resolve("loot_bindings/err.json");
            Files.createDirectories(invalid.getParent());
            Files.writeString(invalid, "[{target:'minecraft:test',config:'absent'}]");
            try {
                AllDataLoader.loadAllData(rm);
                throw new AssertionError("Malformed binding accepted");
            } catch (IllegalStateException expected) {
                assert bindings() == previous;
                assert rm.listResources("recipe", key -> true).size() == 6;
                assert ItemUnificationSolver.ALL_MAP.get("probe").size() == 3;
            }
            Files.delete(invalid);
            AllDataLoader.loadAllData(rm);
            assert rm.listResources("recipe", key -> true).size() == 2;
            BetterLootConfig.enableRecipes = false;
            AllDataLoader.loadAllData(rm);
            assert rm.listResources("recipe", key -> true).isEmpty();
            BetterLootConfig.enableRecipes = true;
            Files.delete(group);
            AllDataLoader.loadAllData(rm);
            assert rm.listResources("recipe", key -> true).isEmpty();
        }
    }

    public static void main(String[] args) throws Exception {
        if (!RuntimeCheck.class.desiredAssertionStatus()) throw new AssertionError("Require -ea");
        ConditionCheck.run();
        var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
        var field = loader.getClass().getDeclaredField("configDir");
        field.setAccessible(true);
        field.set(loader, Path.of("."));
        try (var real = manager(Path.of("generated"))) {
            AllDataLoader.loadAllData(real);
            assert bindings().size() == Integer.parseInt(args[1]);
        }
        recipes(args[0]);
        reload();
    }
}
