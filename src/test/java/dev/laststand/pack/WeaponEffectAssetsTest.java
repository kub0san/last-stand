package dev.laststand.pack;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.laststand.model.bettermodel.BetterModelAssetLoader;
import dev.laststand.weapon.effect.WeaponStyle;
import dev.laststand.weapon.effect.WeaponStyles;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Every sound and effect model a weapon style names must ship with the plugin. */
class WeaponEffectAssetsTest {
    @Test
    void everyStyleResolves() throws Exception {
        PackSource pack;
        try (var in = WeaponEffectAssetsTest.class.getClassLoader().getResourceAsStream("laststand-resource-pack.zip")) {
            assertNotNull(in);
            pack = PackSource.fromZip("static", in);
        }
        Map<String, byte[]> files = pack.entries();
        String base = "assets/laststand/";
        JsonObject sounds = JsonParser.parseString(
                new String(files.get(base + "sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        for (WeaponStyle style : List.of(WeaponStyles.M9, WeaponStyles.M1911, WeaponStyles.SKORPION,
                WeaponStyles.GRENADE, WeaponStyles.M203, WeaponStyles.EXPLOSION, WeaponStyles.FLAME)) {
            for (String event : new String[]{style.fireSound(), style.reloadSound(), style.ambientSound()}) {
                if (event == null) continue;
                assertTrue(event.startsWith("laststand:"), event);
                String key = event.substring("laststand:".length());
                assertTrue(sounds.has(key), style.id() + " -> sounds.json " + key);
                assertTrue(files.containsKey(base + "sounds/" + key + ".ogg"), style.id() + " -> " + key + ".ogg");
            }
            for (String model : new String[]{style.tracerModel(), style.muzzleModel(), style.impactModel()}) {
                if (model == null) continue;
                String path = "laststand/" + model + ".bbmodel";
                assertTrue(BetterModelAssetLoader.BUNDLED.contains(path), style.id() + " -> " + path);
                try (var in = getClass().getClassLoader().getResourceAsStream("models/" + path)) {
                    assertNotNull(in, path);
                }
            }
        }
    }
}
