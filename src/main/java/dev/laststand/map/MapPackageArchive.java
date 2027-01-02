package dev.laststand.map;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Pure NIO map-package archive reader/writer. A package is a multi-root zip with exactly one
 * top-level folder ({@code <id>/map.yml}, optional {@code <id>/pristine.zip}, optional
 * {@code <id>/world/...}); it is deliberately not the single-folder-unwrap layout of a world
 * snapshot ({@link MapWorldZipper} / {@link MapWorldSupport#unzip}).
 *
 * <p>Import extracts into a staging directory under {@code mapsDir} and only commits (moving
 * {@code staging/<id>} to {@code maps/<id>}) after layout, zip-slip, existing-id and folder==id
 * (#130) checks pass. Staging is deleted in every outcome. No Bukkit types, so the archive
 * mechanics are unit-testable without a server.
 */
final class MapPackageArchive {

    private static final String STAMP = "yyyyMMdd-HHmmss-SSS";
    private static final Set<String> TOP_LEVEL = Set.of("map.yml", "pristine.zip", "world");

    /** Friendly, expected failure from validating or reading a package. */
    static final class PackageException extends IOException {
        PackageException(String message) { super(message); }
    }

    private MapPackageArchive() {}

    /** Whether a command token is a single safe .zip filename inside the exports directory. */
    static boolean isSafeExportFileName(String raw) {
        if (raw == null || raw.isBlank()) return false;
        String name = raw.trim();
        return name.indexOf('/') < 0 && name.indexOf('\\') < 0
                && name.indexOf(':') < 0 && !name.startsWith(".")
                && !name.contains("..")
                && name.toLowerCase(Locale.ROOT).endsWith(".zip");
    }

    /**
     * Writes {@code mapsDir/<id>/} into a uniquely named {@code exportsDir/<id>-<stamp>.zip}.
     * Excludes {@code history/}, {@code *.tmp} and {@code session.lock}; includes {@code world/}
     * only when {@code withWorld} is true.
     *
     * @return the written zip path
     */
    static Path export(Path mapsDir, Path exportsDir, String rawId, boolean withWorld) throws IOException {
        String id = MapIds.requireValid(rawId);
        Path source = mapsDir.resolve(id);
        if (!Files.isDirectory(source)) {
            throw new PackageException("No map folder found for '" + id + "'");
        }
        if (!Files.isRegularFile(source.resolve("map.yml"))) {
            throw new PackageException("Map folder is missing map.yml: " + source);
        }
        Files.createDirectories(exportsDir);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern(STAMP));

        Path target = null;
        for (int attempt = 0; attempt < 1000; attempt++) {
            Path candidate = exportsDir.resolve(id + "-" + stamp
                    + (attempt == 0 ? "" : "-" + attempt) + ".zip");
            if (Files.notExists(candidate)) {
                target = candidate;
                break;
            }
        }
        if (target == null) throw new IOException("Could not allocate a unique export filename for '" + id + "'");

        try (ZipOutputStream zip = new ZipOutputStream(
                Files.newOutputStream(target, StandardOpenOption.CREATE_NEW))) {
            zip.putNextEntry(new ZipEntry(id + "/"));
            zip.closeEntry();
            try (var walk = Files.walk(source)) {
                for (Path path : (Iterable<Path>) walk::iterator) {
                    String relative = source.relativize(path).toString().replace('\\', '/');
                    if (relative.isEmpty()) continue;
                    int slash = relative.indexOf('/');
                    String top = slash < 0 ? relative : relative.substring(0, slash);
                    if (!TOP_LEVEL.contains(top)) continue;
                    if ("world".equals(top) && !withWorld) continue;
                    String fileName = path.getFileName().toString();
                    if ("session.lock".equals(fileName) || fileName.contains(".tmp")) continue;

                    String entryName = id + "/" + relative;
                    if (Files.isDirectory(path)) {
                        zip.putNextEntry(new ZipEntry(entryName.endsWith("/") ? entryName : entryName + "/"));
                        zip.closeEntry();
                    } else {
                        zip.putNextEntry(new ZipEntry(entryName));
                        Files.copy(path, zip);
                        zip.closeEntry();
                    }
                }
            }
        } catch (IOException e) {
            Files.deleteIfExists(target);
            throw e;
        }
        return target;
    }

    /**
     * Validates and imports a package into {@code mapsDir}. Returns the imported map id.
     *
     * @param registryHas optional live-registry id check (production: {@code maps::has})
     */
    static String importPackage(Path zip, Path mapsDir, Predicate<String> registryHas) throws IOException {
        Files.createDirectories(mapsDir);
        Path staging = Files.createTempDirectory(mapsDir, ".import-").toAbsolutePath().normalize();
        try {
            Set<String> roots = new LinkedHashSet<>();
            try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip), StandardCharsets.UTF_8)) {
                ZipEntry entry;
                while ((entry = in.getNextEntry()) != null) {
                    String raw = entry.getName();
                    String normalized = raw.replace('\\', '/');
                    if (normalized.startsWith("/") || normalized.matches("^[A-Za-z]:.*")) {
                        throw new PackageException("Refusing absolute path in package entry: " + raw);
                    }
                    String[] segments = normalized.split("/", -1);
                    for (String segment : segments) {
                        if ("..".equals(segment)) {
                            throw new PackageException("Refusing traversal in package entry: " + raw);
                        }
                    }
                    String top = segments.length > 0 ? segments[0] : "";
                    if (top.isEmpty()) {
                        throw new PackageException("Refusing malformed package entry: " + raw);
                    }
                    Path target = staging.resolve(normalized).normalize();
                    if (!target.startsWith(staging)) {
                        throw new PackageException("Package entry escapes staging directory: " + raw);
                    }
                    roots.add(top);
                    if (entry.isDirectory()) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.copy(in, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    in.closeEntry();
                }
            }

            if (roots.size() != 1) {
                throw new PackageException("Package must have exactly one top-level <id>/ folder, found: " + roots);
            }
            String id = roots.iterator().next();
            if (!MapIds.isValid(id)) {
                throw new PackageException("Invalid map id folder in package: '" + id
                        + "' (use [a-z0-9_-], max 32 chars)");
            }
            Path imported = staging.resolve(id);
            if (!Files.isDirectory(imported)) {
                throw new PackageException("Package root '" + id + "' must be a directory");
            }
            Path target = mapsDir.resolve(id);
            if (Files.exists(target) || (registryHas != null && registryHas.test(id))) {
                throw new PackageException("Map '" + id + "' already exists; refusing to overwrite it");
            }
            Path yml = imported.resolve("map.yml");
            if (!Files.isRegularFile(yml)) {
                throw new PackageException("Package is missing " + id + "/map.yml");
            }
            String declared = declaredId(Files.readString(yml, StandardCharsets.UTF_8));
            if (!MapRegistry.folderMatchesId(id, declared)) {
                throw new PackageException("Package map.yml declares id '" + declared
                        + "' but its folder is '" + id + "'");
            }
            Files.move(imported, target);
            return id;
        } finally {
            MapWorldSupport.deleteFolder(staging);
        }
    }

    /** Reads a top-level {@code id:} scalar without relying on Bukkit's YAML/registry loaders. */
    private static String declaredId(String yaml) {
        for (String line : yaml.split("\\R")) {
            if (line.isBlank() || line.startsWith("#")) continue;
            if (line.charAt(0) == ' ' || line.charAt(0) == '\t') continue;
            if (!line.startsWith("id:")) continue;
            String value = line.substring(3).trim();
            int comment = value.indexOf(" #");
            if (comment >= 0) value = value.substring(0, comment).trim();
            if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                    || (value.startsWith("'") && value.endsWith("'")))) {
                value = value.substring(1, value.length() - 1).trim();
            }
            return MapIds.normalize(value);
        }
        return null;
    }
}
