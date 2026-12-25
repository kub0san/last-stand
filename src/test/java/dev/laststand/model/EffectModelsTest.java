package dev.laststand.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.laststand.model.bettermodel.BetterModelAssetLoader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** BetterModel draws nothing for cubes outside an outliner bone, so guard the effect models. */
class EffectModelsTest {
    @Test
    void everyCubeHasABoneAndTheAnimationExists() throws Exception {
        for (var entry : Map.of("flame_jet", "burn", "explosion_blast", "burst", "muzzle_flash", "flash",
                "impact_spark", "burst", "tracer_m9", "blaze", "tracer_m1911", "blaze",
                "tracer_skorpion", "blaze").entrySet()) {
            String path = "laststand/" + entry.getKey() + ".bbmodel";
            assertTrue(BetterModelAssetLoader.BUNDLED.contains(path), path);
            JsonObject model;
            try (var in = getClass().getClassLoader().getResourceAsStream("models/" + path)) {
                assertNotNull(in, path);
                model = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            var cubes = new HashSet<String>();
            model.getAsJsonArray("elements").forEach(e -> cubes.add(e.getAsJsonObject().get("uuid").getAsString()));
            var bound = new HashSet<String>();
            model.getAsJsonArray("outliner").forEach(bone -> bone.getAsJsonObject().getAsJsonArray("children")
                    .forEach(child -> bound.add(child.getAsString())));
            assertEquals(cubes, bound, path);
            assertEquals(entry.getValue(), model.getAsJsonArray("animations").get(0).getAsJsonObject()
                    .get("name").getAsString());
        }
    }
}
