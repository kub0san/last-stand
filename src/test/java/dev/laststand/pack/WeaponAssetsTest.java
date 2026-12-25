package dev.laststand.pack;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Every model and texture the weapon item definitions reach must be in the bundled pack. */
class WeaponAssetsTest {
    private static final Pattern REF = Pattern.compile("\"laststand:item/([a-z0-9_]+)\"");

    @Test
    void weaponReferencesResolve() throws Exception {
        PackSource pack;
        try (var in = WeaponAssetsTest.class.getClassLoader().getResourceAsStream("laststand-resource-pack.zip")) {
            assertNotNull(in);
            pack = PackSource.fromZip("static", in);
        }
        Map<String, byte[]> files = pack.entries();
        String base = "assets/laststand/";
        for (String id : List.of("grenade_launcher", "m203", "flamethrower", "grenade_shell",
                "m9", "m1911", "skorpion")) {
            assertTrue(files.containsKey(base + "items/" + id + ".json"), id);
        }
        for (var entry : files.entrySet()) {
            if (!entry.getKey().startsWith(base) || !entry.getKey().endsWith(".json")) continue;
            var ref = REF.matcher(new String(entry.getValue(), StandardCharsets.UTF_8));
            while (ref.find()) {
                String name = ref.group(1);
                assertTrue(files.containsKey(base + "models/item/" + name + ".json")
                                || files.containsKey(base + "textures/item/" + name + ".png"),
                        entry.getKey() + " -> " + name);
            }
        }
    }
}
