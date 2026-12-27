package dev.laststand.utility;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.laststand.model.bettermodel.BetterModelAssetLoader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The bundled utility models must be complete enough for BetterModel to draw and animate them. */
class UtilityModelsTest {
    @Test
    void everyUtilityHasABundledModelWithBoundCubesAndItsAnimations() throws Exception {
        for (var entry : Map.of(
                "sentry_gun", Set.of("idle", "pulse", "fire"),
                "tripmine", Set.of("idle", "pulse"),
                "floodlight", Set.of("idle", "pulse")).entrySet()) {
            String modelName = entry.getKey();
            String path = "laststand/" + modelName + ".bbmodel";
            assertTrue(BetterModelAssetLoader.BUNDLED.contains(path), path);
            JsonObject model;
            try (var in = getClass().getClassLoader().getResourceAsStream("models/" + path)) {
                assertNotNull(in, path);
                model = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            assertEquals("laststand_" + modelName, model.get("name").getAsString(), path);
            assertFalse(model.getAsJsonArray("textures").isEmpty(), path + " needs a texture");
            assertTrue(model.getAsJsonObject("meta").get("format_version").getAsString().startsWith("5"), path);

            Set<String> cubes = new HashSet<>();
            for (var element : model.getAsJsonArray("elements")) {
                cubes.add(element.getAsJsonObject().get("uuid").getAsString());
            }
            Set<String> bound = new HashSet<>();
            Set<String> bones = new HashSet<>();
            collectBones(model.getAsJsonArray("outliner"), bound, bones);
            assertEquals(cubes, bound, path + " has cubes outside bones");

            Set<String> animations = new HashSet<>();
            for (var animation : model.getAsJsonArray("animations")) {
                JsonObject anim = animation.getAsJsonObject();
                animations.add(anim.get("name").getAsString());
                assertTrue(bones.containsAll(anim.getAsJsonObject("animators").keySet()),
                        path + " animates an unknown bone");
            }
            assertTrue(animations.containsAll(entry.getValue()), path + " has " + animations);
        }
    }

    private static void collectBones(JsonArray nodes, Set<String> bound, Set<String> bones) {
        for (var node : nodes) {
            if (!node.isJsonObject()) continue;
            JsonObject bone = node.getAsJsonObject();
            bones.add(bone.get("uuid").getAsString());
            for (var child : bone.getAsJsonArray("children")) {
                if (!child.isJsonObject()) {
                    bound.add(child.getAsString());
                }
            }
        }
    }
}
