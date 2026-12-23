package dev.laststand.pack.merge;

import dev.laststand.pack.PackSource;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Merges asset sources into one path → bytes map with explicit collision and path rules.
 *
 * <ul>
 *   <li>Paths must be canonical, relative, forward-slash separated (no empty/"."/".." segments, no
 *       drive prefix, no backslash, no control characters, no leading/trailing separator).</li>
 *   <li>A duplicate path with identical contents is allowed (deduplicated).</li>
 *   <li>A duplicate path with different contents is an error — never silently overwritten.</li>
 * </ul>
 *
 * <p>{@code pack.mcmeta} is metadata, not an ordinary asset: the builder captures it separately and
 * does not pass it through here. The result is a sorted {@link TreeMap} (deterministic order).</p>
 *
 * <p>Ported from shenanigans-core's {@code merge.PackMerger} (kub0san/shenanigans-core, GPL-3.0).</p>
 */
public final class PackMerger {

    private PackMerger() {
    }

    /** Merges the given sources; throws {@link IllegalArgumentException} on an unsafe or conflicting path. */
    public static Map<String, byte[]> merge(List<PackSource> sources) {
        Map<String, byte[]> merged = new TreeMap<>();
        for (PackSource source : sources) {
            for (var entry : source.entries().entrySet()) {
                String path = entry.getKey();
                validatePath(path);
                byte[] existing = merged.putIfAbsent(path, entry.getValue());
                if (existing != null && !Arrays.equals(existing, entry.getValue())) {
                    throw new IllegalArgumentException(
                            "Conflicting asset '" + path + "' (different contents in " + source.name() + ")");
                }
            }
        }
        return merged;
    }

    private static void validatePath(String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Blank asset path");
        }
        if (path.startsWith("/") || path.endsWith("/") || path.indexOf('\\') >= 0) {
            throw new IllegalArgumentException("Non-canonical asset path: " + path);
        }
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c < 0x20 || c == 0x7F || c == ':') {
                throw new IllegalArgumentException("Illegal character in asset path: " + path);
            }
        }
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                throw new IllegalArgumentException("Non-canonical segment in asset path: " + path);
            }
        }
    }
}
