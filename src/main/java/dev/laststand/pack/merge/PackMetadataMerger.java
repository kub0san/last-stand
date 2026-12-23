package dev.laststand.pack.merge;

import java.nio.charset.StandardCharsets;
import java.util.logging.Logger;

/**
 * Chooses the final {@code pack.mcmeta} for the merged pack.
 *
 * <p>The static source pack's metadata is authoritative: it already declares the format range
 * {@code [75,0]..[999,0]} that covers 1.21.11 through 26.x, and its absence of
 * {@code supported_formats} is required for 26.x clients. A generated source's metadata is not
 * copied over it.</p>
 *
 * <p><b>shortcut:</b> overlay declarations from secondary sources are not merged. If a generated
 * pack ever ships overlays that must survive, merge its {@code overlays} block here instead of
 * discarding it.</p>
 *
 * <p>Ported from shenanigans-core's {@code merge.PackMetadataMerger}
 * (kub0san/shenanigans-core, GPL-3.0).</p>
 */
public final class PackMetadataMerger {

    private PackMetadataMerger() {
    }

    /**
     * Returns the authoritative metadata bytes. {@code staticMeta} wins; a non-null
     * {@code secondaryMeta} is logged but not applied.
     */
    public static byte[] merge(byte[] staticMeta, byte[] secondaryMeta, Logger logger) {
        if (staticMeta == null) {
            throw new IllegalArgumentException("Static pack.mcmeta is required");
        }
        if (secondaryMeta != null && logger != null) {
            logger.fine("[pack] ignoring secondary pack.mcmeta ("
                    + new String(secondaryMeta, StandardCharsets.UTF_8) + "); static metadata is authoritative");
        }
        return staticMeta;
    }
}
