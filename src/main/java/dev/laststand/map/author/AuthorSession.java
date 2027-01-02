package dev.laststand.map.author;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import dev.laststand.map.MapProblem;
import java.util.List;
import java.util.UUID;

/**
 * Mutable per-admin authoring state. Holds only data (no Bukkit player/world references) so the
 * selection and recording rules stay unit-testable. All access happens on the server main thread.
 */
public final class AuthorSession {

    private final UUID player;
    private final String mapId;
    private long lastActionMillis;
    private BlockPos corner1;
    private BlockPos corner2;
    // Route-recording state (used by the path recorder task).
    private boolean recording;
    private String recordingPathId;
    private final java.util.List<BlockPos> recordingSamples = new java.util.ArrayList<>();
    private boolean recordingCapNotified;
    // Empty paths cannot be saved (the loader requires >=1 waypoint), so `path add` keeps them as
    // session drafts until the first add-wp/record-stop produces a waypoint.
    private final java.util.Set<String> pathDrafts = new java.util.HashSet<>();
    private List<MapProblem> lastProblems = List.of();

    AuthorSession(UUID player, String mapId) {
        this.player = player;
        this.mapId = mapId;
        this.lastActionMillis = System.currentTimeMillis();
    }

    public UUID player() { return player; }
    public String mapId() { return mapId; }
    public long lastActionMillis() { return lastActionMillis; }
    public void touch() { this.lastActionMillis = System.currentTimeMillis(); }

    public BlockPos corner1() { return corner1; }
    public BlockPos corner2() { return corner2; }

    public void setCorner1(BlockPos pos) { this.corner1 = pos; touch(); }
    public void setCorner2(BlockPos pos) { this.corner2 = pos; touch(); }

    /** Normalized selection cuboid from the two wand corners, or null until both are set. */
    public Cuboid selection() {
        if (corner1 == null || corner2 == null) return null;
        return new Cuboid(corner1, corner2);
    }

    public boolean recording() { return recording; }
    public String recordingPathId() { return recordingPathId; }
    public java.util.List<BlockPos> recordingSamples() { return recordingSamples; }
    /** True once the sampler has told this player the sample cap was reached (avoids spam). */
    public boolean recordingCapNotified() { return recordingCapNotified; }
    public void setRecordingCapNotified(boolean value) { this.recordingCapNotified = value; }

    public void startRecording(String pathId) {
        this.recording = true;
        this.recordingPathId = pathId;
        this.recordingSamples.clear();
        this.recordingCapNotified = false;
        touch();
    }

    public void addSample(BlockPos pos, int cap) {
        if (recordingSamples.size() < cap) recordingSamples.add(pos);
    }

    public void stopRecording() {
        this.recording = false;
        this.recordingPathId = null;
    }

    /** Clears every piece of in-progress recording state (path stop/cancel/abort). */
    public void cancelRecording() {
        this.recording = false;
        this.recordingPathId = null;
        this.recordingSamples.clear();
        this.recordingCapNotified = false;
    }

    /** Case-insensitive check for a session draft path created with {@code path add}. */
    public boolean isPathDraft(String pathId) {
        if (pathId == null) return false;
        for (String draft : pathDrafts) if (draft.equalsIgnoreCase(pathId.trim())) return true;
        return false;
    }

    public void addPathDraft(String pathId) {
        if (pathId != null && !pathId.isBlank()) pathDrafts.add(pathId.trim());
    }

    public void removePathDraft(String pathId) {
        pathDrafts.removeIf(draft -> draft.equalsIgnoreCase(pathId == null ? "" : pathId.trim()));
    }

    /** Latest validation problems for the session map (errors and warnings). */
    public List<MapProblem> lastProblems() { return lastProblems; }
    public void setLastProblems(List<MapProblem> problems) {
        this.lastProblems = problems == null ? List.of() : List.copyOf(problems);
    }
}
