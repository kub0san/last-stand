package dev.laststand.map;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Pure NIO helper that zips a world folder into the single-top-level-folder layout expected by
 * {@link MapWorldSupport#unzip}. The live {@code session.lock} is excluded. No Bukkit types, so
 * the archive layout is unit-testable without a server.
 */
final class MapWorldZipper {

    private MapWorldZipper() {}

    /**
     * Archives {@code sourceDir} under one root named {@code rootName}/... into {@code targetZip}.
     * Writes to a sibling {@code .tmp} file and atomically replaces the target on success.
     *
     * @return the number of entries written
     */
    static int zipWorld(Path sourceDir, String rootName, Path targetZip) throws IOException {
        if (!Files.isDirectory(sourceDir)) {
            throw new IOException("World folder does not exist: " + sourceDir);
        }
        Path tmp = targetZip.resolveSibling(targetZip.getFileName() + ".tmp");
        int entries = 0;
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(tmp))) {
            try (Stream<Path> walk = Files.walk(sourceDir)) {
                for (Path path : (Iterable<Path>) walk::iterator) {
                    String fileName = path.getFileName().toString();
                    if ("session.lock".equals(fileName)) continue;
                    String relative = sourceDir.relativize(path).toString().replace('\\', '/');
                    String entryName = relative.isEmpty()
                            ? rootName + "/"
                            : rootName + "/" + relative;
                    if (Files.isDirectory(path)) {
                        if (!entryName.endsWith("/")) entryName += "/";
                        zip.putNextEntry(new ZipEntry(entryName));
                        zip.closeEntry();
                    } else {
                        zip.putNextEntry(new ZipEntry(entryName));
                        Files.copy(path, zip);
                        zip.closeEntry();
                    }
                    entries++;
                }
            }
        } catch (IOException e) {
            Files.deleteIfExists(tmp);
            throw e;
        }
        try {
            Files.move(tmp, targetZip, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException atomicUnsupported) {
            Files.move(tmp, targetZip, StandardCopyOption.REPLACE_EXISTING);
        }
        return entries;
    }
}
