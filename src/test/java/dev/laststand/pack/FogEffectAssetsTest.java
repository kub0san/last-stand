package dev.laststand.pack;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** The Thick Fog post-effect and its depth-aware shader must ship in the built resource pack. */
class FogEffectAssetsTest {
    @Test
    void fogEffectAndDepthAwareShaderAreBundled() throws Exception {
        PackSource pack;
        try (InputStream in = FogEffectAssetsTest.class.getClassLoader()
                .getResourceAsStream("laststand-resource-pack.zip")) {
            assertNotNull(in, "bundled static pack must be on the classpath");
            pack = PackSource.fromZip("static", in);
        }
        String json = new String(pack.entries().get("assets/laststand/post_effect/fog.json"),
                StandardCharsets.UTF_8);
        String shader = new String(pack.entries().get("assets/laststand/shaders/post/fog.fsh"),
                StandardCharsets.UTF_8);

        assertNotNull(json, "fog.json must be bundled");
        assertNotNull(shader, "fog.fsh must be bundled");
        assertTrue(json.contains("laststand:post/fog"));
        assertTrue(json.contains("use_depth_buffer"));
        assertTrue(json.contains("MainDepth"));
        assertTrue(json.contains("\"output\": \"swap\""));
        assertTrue(json.contains("\"output\": \"minecraft:main\""));
        assertTrue(shader.contains("uniform sampler2D MainDepthSampler;"));
        assertTrue(shader.contains("MainDepthSize"));
        assertTrue(shader.contains("smoothstep(FogStart, FogEnd, depthDistance)"));
        assertTrue(shader.contains("CAMERA_NEAR"));
        assertTrue(shader.contains("CAMERA_FAR"));
    }
}
