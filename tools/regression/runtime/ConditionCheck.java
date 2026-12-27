import com.google.gson.*;
import com.zibura.better_loot_zibura.loot.util.LootBindingLoader;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.resources.Identifier;
import java.util.*;

class ConditionCheck {
    static net.minecraft.core.HolderLookup.Provider regs;

    // A valid control pool must survive even when the tested pool is rejected.
    static void check(String condition, String function, int expected) {
        var rows = new JsonArray();
        for (String test : List.of(condition, "{}")) {
            var groups = JsonParser.parseString("[{items:[{id:'minecraft:apple'}]}]").getAsJsonArray();
            if (rows.isEmpty() && function != null) {
                groups.get(0).getAsJsonObject().add("jsonFunction", JsonParser.parseString(function));
            }
            var pool = new JsonArray();
            pool.add(groups);
            pool.add(1);
            pool.add(1);
            pool.add(JsonParser.parseString(test));
            rows.add(pool);
        }
        var weighted = new JsonArray();
        weighted.add(rows);
        weighted.add(1);
        var config = new JsonArray();
        config.add(weighted);
        var binding = new JsonObject();
        binding.add("config", config);
        LootBindingLoader.replaceBindings(Map.of("minecraft:test", binding));
        var table = new LootTable.Builder() {
            int count;
            @Override public LootTable.Builder pool(net.minecraft.world.level.storage.loot.LootPool pool) {
                Objects.requireNonNull(pool);
                count++;
                return this;
            }
        };
        LootBindingLoader.applyBinding(Identifier.parse("minecraft:test"), table, regs);
        assert table.count == expected : condition + " / " + function + " pools=" + table.count;
    }

    static void run() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        regs = net.minecraft.data.registries.VanillaRegistries.createLookup();
        net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(p -> p.apply());
        for (String value : List.of(
                "{function:'minecraft:set_count',count:2}",
                "[{function:'minecraft:set_count',count:2}]")) {
            check("{}", value, 2);
        }
        for (String value : List.of(
                "{type:'minecraft:set_count',count:2}",
                "[]",
                "false",
                "{function:'missing:invalid'}",
                "[{function:'minecraft:set_count',count:2},false]",
                "{function:'minecraft:set_count'}")) {
            check("{}", value, 1);
        }
        for (String value : List.of(
                "{}",
                "{customCondition:{condition:'minecraft:random_chance',chance:0.5}}",
                "{customCondition:{condition:'minecraft:killed_by_player'}}",
                "{customCondition:[{condition:'minecraft:survives_explosion'}]}")) {
            check(value, null, 2);
        }
        for (String value : List.of(
                "{customCondition:{type:'minecraft:random_chance',chance:0.5}}",
                "null",
                "3",
                "{customCondition:null}",
                "{customCondition:[]}",
                "{customCondition:{condition:'missing:unknown'}}",
                "{customCondition:[{condition:'minecraft:random_chance',chance:0.5},false]}",
                "{customCondition:{condition:'minecraft:random_chance'}}",
                "{matchBiome:[]}",
                "{matchBiome:'missing:unknown'}",
                "{matchTime:[0,1,1]}",
                "{killedByPlayer:'invalid'}",
                "{customConditon:{}}")) {
            check(value, null, 1);
        }
    }
}
