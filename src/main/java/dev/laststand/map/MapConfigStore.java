package dev.laststand.map;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * Owns the on-disk {@code maps/<id>/map.yml} lifecycle for authoring: validated writes,
 * timestamped backups, undo and history pruning.
 *
 * <p>The parse/validation gate is injectable ({@link DefinitionGate}) so the file mechanics can
 * be unit-tested without a live server registry (a full {@link MapDefinition#load} invokes
 * {@code Material.isSolid()}); production wires {@code MapDefinition::load}. The optional
 * semantic check supplies the structured problems; only {@link MapProblem.Severity#ERROR}
 * blocks a write. Every mutation follows: temp file → parse → semantic check → backup current →
 * atomic replace. An invalid candidate never replaces the real file.
 */
public final class MapConfigStore {

    /** Parses a candidate map file (production: {@link MapDefinition#load(File)}). */
    @FunctionalInterface
    public interface DefinitionGate {
        MapDefinition load(File candidate) throws Exception;
    }

    /** Result of a save/undo attempt. {@code ok=false} carries either a message or problems. */
    public record SaveResult(boolean ok, String message, MapDefinition definition,
                             List<MapProblem> problems) {
        public static SaveResult success(MapDefinition definition, List<MapProblem> problems) {
            return new SaveResult(true, null, definition, problems == null ? List.of() : problems);
        }

        public static SaveResult rejected(List<MapProblem> errors) {
            return new SaveResult(false, "Invalid map definition", null, List.copyOf(errors));
        }

        public static SaveResult failure(String message) {
            return new SaveResult(false, message, null, List.of());
        }

        /** Errors among the returned problems; empty on success-with-only-warnings. */
        public List<MapProblem> errors() {
            return problems.stream().filter(MapProblem::isError).toList();
        }
    }

    private final File mapsDir;
    private final DefinitionGate gate;
    private final Function<MapDefinition, List<MapProblem>> semanticCheck;
    private final Logger logger;
    private final int historyLimit;
    private final java.util.concurrent.atomic.AtomicLong sequence = new java.util.concurrent.atomic.AtomicLong();

    public MapConfigStore(File mapsDir, DefinitionGate gate,
                          Function<MapDefinition, List<MapProblem>> semanticCheck, Logger logger) {
        this(mapsDir, gate, semanticCheck, logger, 20);
    }

    /** Test/config constructor with an explicit history retention limit. */
    public MapConfigStore(File mapsDir, DefinitionGate gate,
                          Function<MapDefinition, List<MapProblem>> semanticCheck, Logger logger,
                          int historyLimit) {
        this.mapsDir = mapsDir;
        this.gate = gate;
        this.semanticCheck = semanticCheck;
        this.logger = logger == null ? Logger.getLogger(MapConfigStore.class.getName()) : logger;
        this.historyLimit = Math.max(1, historyLimit);
    }

    public File mapsDir() {
        return mapsDir;
    }

    public File mapDir(String id) {
        return new File(mapsDir, MapIds.requireValid(id));
    }

    public File mapFile(String id) {
        return new File(mapDir(id), "map.yml");
    }

    public String read(String id) throws IOException {
        File file = mapFile(id);
        if (!file.isFile()) throw new IOException("Map config not found: " + file);
        return Files.readString(file.toPath(), StandardCharsets.UTF_8);
    }

    /**
     * Validates and writes new YAML for the map, backing up the previous file. Never throws for
     * expected authoring failures — they come back as a failed {@link SaveResult}.
     */
    public SaveResult save(String id, String yaml) {
        File dir = mapDir(id);
        File target = new File(dir, "map.yml");
        File temp = new File(dir, "map.yml.tmp-" + sequence.incrementAndGet());
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) {
                return SaveResult.failure("Could not create map folder: " + dir);
            }
            Files.writeString(temp.toPath(), yaml, StandardCharsets.UTF_8);

            MapDefinition definition;
            try {
                definition = gate.load(temp);
            } catch (Exception e) {
                deleteQuietly(temp);
                return SaveResult.failure(rootMessage(e));
            }

            List<MapProblem> problems = semanticCheck == null ? List.of()
                    : List.copyOf(semanticCheck.apply(definition));
            List<MapProblem> errors = problems.stream().filter(MapProblem::isError).toList();
            if (!errors.isEmpty()) {
                deleteQuietly(temp);
                return SaveResult.rejected(errors);
            }

            if (target.isFile()) backup(id, target);
            replace(temp, target);
            pruneHistory(id);
            return SaveResult.success(definition, problems);
        } catch (IOException e) {
            deleteQuietly(temp);
            logger.warning("Could not save map.yml for " + id + ": " + e.getMessage());
            return SaveResult.failure("Could not write map.yml: " + e.getMessage());
        }
    }

    /**
     * Restores the newest pre-edit backup. The current file is first copied to an
     * {@code undo-snapshot-*} safety backup. Returns failure when no history exists or the
     * backup no longer parses.
     */
    public SaveResult undo(String id) {
        File dir = mapDir(id);
        File history = new File(dir, "history");
        File[] backups = history.listFiles((d, name) ->
                name.startsWith("map-") && name.endsWith(".yml"));
        if (backups == null || backups.length == 0) {
            return SaveResult.failure("No edit history to undo for map " + id);
        }
        File newest = java.util.Arrays.stream(backups)
                .max(Comparator.comparing(File::getName))
                .orElseThrow();
        File target = mapFile(id);
        try {
            // Validate the backup before touching the live file.
            MapDefinition definition;
            try {
                definition = gate.load(newest);
            } catch (Exception e) {
                return SaveResult.failure("Newest backup is invalid, refusing undo: " + rootMessage(e));
            }
            if (target.isFile()) {
                if (!history.isDirectory()) history.mkdirs();
                File safety = new File(history, "undo-snapshot-" + stamp() + "-" + sequence.incrementAndGet() + ".yml");
                Files.copy(target.toPath(), safety.toPath());
            }
            Files.copy(newest.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
            pruneHistory(id);
            return SaveResult.success(definition, List.of());
        } catch (IOException e) {
            logger.warning("Undo failed for " + id + ": " + e.getMessage());
            return SaveResult.failure("Could not undo map.yml: " + e.getMessage());
        }
    }

    /** Copies the current map.yml into history without replacing it (used before destructive ops). */
    public File backupNow(String id) throws IOException {
        File target = mapFile(id);
        if (!target.isFile()) throw new IOException("Map config not found: " + target);
        return backup(id, target);
    }

    private File backup(String id, File target) throws IOException {
        File history = new File(mapDir(id), "history");
        if (!history.isDirectory() && !history.mkdirs()) {
            throw new IOException("Could not create history folder: " + history);
        }
        File backup = new File(history, "map-" + stamp() + "-" + sequence.incrementAndGet() + ".yml");
        Files.copy(target.toPath(), backup.toPath());
        return backup;
    }

    private void pruneHistory(String id) {
        File history = new File(mapDir(id), "history");
        File[] backups = history.listFiles((d, name) ->
                name.startsWith("map-") && name.endsWith(".yml"));
        if (backups == null || backups.length <= historyLimit) return;
        List<File> sorted = java.util.Arrays.stream(backups)
                .sorted(Comparator.comparing(File::getName).reversed())
                .toList();
        for (int i = historyLimit; i < sorted.size(); i++) deleteQuietly(sorted.get(i));
    }

    private static void replace(File temp, File target) throws IOException {
        try {
            Files.move(temp.toPath(), target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String stamp() {
        return new java.text.SimpleDateFormat("yyyyMMdd-HHmmss-SSS")
                .format(new java.util.Date());
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return t.getMessage() == null ? e.getClass().getSimpleName() : t.getMessage();
    }

    private static void deleteQuietly(File file) {
        try {
            Files.deleteIfExists(file.toPath());
        } catch (IOException ignored) {
            file.deleteOnExit();
        }
    }
}
