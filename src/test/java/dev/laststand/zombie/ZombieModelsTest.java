package dev.laststand.zombie;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.laststand.core.ZombieAnim;
import dev.laststand.model.bettermodel.BetterModelAssetLoader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ZombieModelsTest {
    private static final List<String> REQUIRED = List.of("idle", "walk", "spawn", "attack", "damage",
            "death", "death_burn", "death_explode");

    @Test
    void everyTypeHasABundledModelWithTheRequiredAnimations() throws Exception {
        for (ZombieType type : ZombieType.values()) {
            String name = ZombieAnim.modelName(type.name());
            String path = "laststand/" + name + ".bbmodel";
            assertTrue(BetterModelAssetLoader.BUNDLED.contains(path), path);
            JsonObject model;
            try (var in = getClass().getClassLoader().getResourceAsStream("models/" + path)) {
                assertNotNull(in, path);
                model = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            assertEquals("laststand_" + name, model.get("name").getAsString(), path);
            Set<String> names = new HashSet<>();
            model.getAsJsonArray("animations")
                    .forEach(a -> names.add(a.getAsJsonObject().get("name").getAsString()));
            assertTrue(names.containsAll(REQUIRED), path + " has " + names);

            boolean hitbox = false;
            for (var e : model.getAsJsonArray("elements")) {
                var o = e.getAsJsonObject();
                if (o.has("type") && "bounding_box".equals(o.get("type").getAsString())
                        && "b_hitbox".equals(o.get("name").getAsString())) {
                    hitbox = true;
                }
            }
            assertTrue(hitbox, path + " needs a b_hitbox bounding box");
            assertFalse(model.getAsJsonArray("textures").isEmpty(), path + " has no texture");
            Set<String> bones = new HashSet<>();
            collectBones(model.getAsJsonArray("outliner"), bones);
            for (var a : model.getAsJsonArray("animations")) {
                assertTrue(bones.containsAll(a.getAsJsonObject().getAsJsonObject("animators").keySet()), path);
            }
        }
    }

    private static void collectBones(com.google.gson.JsonArray nodes, Set<String> out) {
        for (var node : nodes) {
            if (!node.isJsonObject()) continue;
            out.add(node.getAsJsonObject().get("uuid").getAsString());
            collectBones(node.getAsJsonObject().getAsJsonArray("children"), out);
        }
    }
}
