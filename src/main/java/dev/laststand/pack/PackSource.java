package dev.laststand.pack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.zip.ZipInputStream;

/**
 * One named source of pack assets, as a path → bytes map.
 *
 * <p>Deeply immutable: the constructor clones every byte array and {@link #entries()} returns a
 * deep copy, so neither the input map's arrays nor the exposed arrays can be mutated after
 * construction. Two kinds are used: the static source (the bundled {@code resourcepack/} ZIP) and
 * a generated directory; both normalise to the same shape.</p>
 *
 * <p>Ported from shenanigans-core's {@code ResourcePackSource} (kub0san/shenanigans-core,
 * GPL-3.0).</p>
 */
public record PackSource(String name, Map<String, byte[]> entries) {

    public PackSource {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(entries, "entries");
        Map<String, byte[]> copy = new LinkedHashMap<>();
        entries.forEach((path, bytes) -> copy.put(path, bytes.clone()));
        entries = copy;
    }

    @Override
    public Map<String, byte[]> entries() {
        Map<String, byte[]> copy = new LinkedHashMap<>(entries.size());
        entries.forEach((path, bytes) -> copy.put(path, bytes.clone()));
        return copy;
    }

    /**
     * Internal zero-copy view for same-package consumers (the builder). The map is unmodifiable,
     * but its arrays are the stored ones — callers must not mutate them. Not public: the cloning
     * {@link #entries()} is the supported API.
     */
    Map<String, byte[]> entriesView() {
        return java.util.Collections.unmodifiableMap(entries);
    }

    /**
     * Reads a ZIP (e.g. the bundled static pack) into a source. Directory entries are skipped.
     * Duplicate entry names are rejected so a collision cannot be hidden before the merger sees it.
     */
    public static PackSource fromZip(String name, InputStream zip) throws IOException {
        Map<String, byte[]> entries = new TreeMap<>();
        try (var in = new ZipInputStream(zip)) {
            var entry = in.getNextEntry();
            while (entry != null) {
                if (!entry.isDirectory()) {
                    byte[] data = in.readAllBytes();
                    if (entries.putIfAbsent(entry.getName(), data) != null) {
                        throw new IllegalArgumentException(
                                "Duplicate ZIP entry: " + entry.getName());
                    }
                }
                entry = in.getNextEntry();
            }
        }
        return new PackSource(name, entries);
    }

    /**
     * Reads a directory tree (e.g. a generated pack) into a source. The directory must exist and
     * be a directory; symbolic links are rejected so a generated tree cannot read outside its
     * root. An I/O failure propagates as {@link IOException}.
     */
    public static PackSource fromDirectory(String name, Path directory) throws IOException {
        if (!Files.exists(directory)) {
            throw new IOException("Pack directory does not exist: " + directory);
        }
        if (!Files.isDirectory(directory)) {
            throw new IOException("Pack path is not a directory: " + directory);
        }
        Path root = directory.toAbsolutePath().normalize();
        Map<String, byte[]> entries = new TreeMap<>();
        try (var walk = Files.walk(root)) {
            for (Path file : (Iterable<Path>) walk::iterator) {
                if (!Files.isRegularFile(file)) continue;
                if (Files.isSymbolicLink(file)) {
                    throw new IOException("Symbolic link in pack directory: " + file);
                }
                String relative = root.relativize(file.toAbsolutePath().normalize())
                        .toString().replace('\\', '/');
                entries.put(relative, Files.readAllBytes(file));
            }
        }
        return new PackSource(name, entries);
    }
}
