package dev.laststand.pack;

import dev.laststand.LastStandPlugin;

import java.io.InputStream;
import java.util.List;
import java.util.logging.Level;

/**
 * Builds the resource pack at startup from the bundled static ZIP.
 *
 * <p>The static pack is read from the jar classpath and is the only source today. A missing or
 * unreadable pack, or a failed build, disables distribution but never aborts plugin enable: the
 * failure is logged and {@code null} is returned.</p>
 *
 * <p>Reworked from shenanigans-core's {@code ResourcePackBootstrap}
 * (kub0san/shenanigans-core, GPL-3.0): no model engine, no generated pack directory.</p>
 */
public final class PackBootstrap {

    private static final String STATIC_PACK = "laststand-resource-pack.zip";

    private PackBootstrap() {
    }

    /** Builds the artifact from the bundled pack. Never throws; returns null on failure. */
    public static PackArtifact init(LastStandPlugin plugin) {
        try (InputStream in = plugin.getResource(STATIC_PACK)) {
            if (in == null) {
                throw new IllegalStateException("Bundled resource pack missing from the jar: " + STATIC_PACK);
            }
            PackSource source = PackSource.fromZip("static", in);
            return PackBuilder.build(List.of(source));
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not build the resource pack; custom pack disabled", e);
            return null;
        }
    }
}
