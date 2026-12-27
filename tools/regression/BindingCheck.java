import com.google.gson.*;
import com.zibura.better_loot_zibura.loot.util.*;
import java.nio.file.*;
import java.util.*;

public class BindingCheck {
    static List<Path> files(Path dir) throws Exception {
        try (var paths = Files.walk(dir)) {
            var files = paths.filter(p -> p.toString().endsWith(".json")).sorted().toList();
            if (files.isEmpty()) throw new AssertionError("No JSON in " + dir);
            return files;
        }
    }

    static void reject(LootReferenceResolver resolver, String value, String message) {
        try {
            resolver.link(JsonParser.parseString(value));
        } catch (IllegalArgumentException expected) {
            if (!expected.getMessage().contains(message)) throw expected;
            return;
        }
        throw new AssertionError("Invalid input accepted: " + value);
    }

    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args[0]);
        var raw = new JsonObject();
        for (Path file : files(dir.resolve("loot_pools"))) {
            var json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            json.entrySet().forEach(e -> raw.add(e.getKey(), e.getValue()));
        }
        var registry = LootMatrixExpander.expand(LootRecursiveTemplateExpander.expand(raw));
        var resolver = new LootReferenceResolver(registry);
        Map<String,Integer> counts = new TreeMap<>();
        for (Path file : files(dir.resolve("loot_bindings"))) {
            try {
                for (var entry : resolver.link(JsonParser.parseString(Files.readString(file)))) {
                    var binding = entry.getAsJsonObject();
                    String target = binding.get("target").getAsString();
                    int count = 0;
                    for (var row : binding.getAsJsonArray("config")) {
                        for (var pool : row.getAsJsonArray().get(0).getAsJsonArray()) {
                            if (pool.getAsJsonArray().get(0).getAsJsonArray().size() == 0)
                                throw new AssertionError("Empty pool: " + target);
                            count++;
                        }
                    }
                    if (count == 0 || counts.put(target, count) != null)
                        throw new AssertionError("Empty or duplicate target: " + target);
                }
            } catch (RuntimeException e) {
                throw new IllegalStateException(file.toString(), e);
            }
        }
        var bad = new LootReferenceResolver(JsonParser.parseString("{'a':'b','b':'a'}").getAsJsonObject());
        reject(bad, "{'target':'test:x','config':'missing'}", "Undefined");
        reject(bad, "{'target':'test:x','config':'a'}", "Cyclic");
        reject(bad, "{'target':'test:x'}", "Invalid binding");
        reject(bad, "{'target':'test:x','config':[[1]]}", "Expected");
        System.out.println(new Gson().toJson(counts));
    }
}
