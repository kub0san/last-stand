package dev.laststand.pack;

import dev.laststand.pack.merge.PackMerger;
import dev.laststand.pack.merge.PackMetadataMerger;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Logger;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Assembles the unified resource pack from asset sources into a deterministic {@link PackArtifact}.
 *
 * <p>The first source is the static pack and its {@code pack.mcmeta} is authoritative; metadata
 * from any later source is captured separately and not applied (see {@link PackMetadataMerger}).
 * Metadata is removed from the asset merge so a static/secondary metadata conflict cannot abort
 * the build before the metadata policy runs.</p>
 *
 * <p>Determinism: entries are emitted in sorted path order with a fixed local timestamp and
 * compression level, so identical inputs always produce identical bytes and hash regardless of the
 * JVM default time zone.</p>
 *
 * <p>Ported from shenanigans-core's {@code ResourcePackBuilder} (kub0san/shenanigans-core,
 * GPL-3.0).</p>
 */
public final class PackBuilder {

    /** Fixed local timestamp (the ZIP epoch) via {@link ZipEntry#setTimeLocal} — time-zone safe. */
    private static final LocalDateTime FIXED_TIME =
            LocalDateTime.of(1980, 1, 1, 0, 0, 0);

    private static final String METADATA = "pack.mcmeta";
    private static final String PACK_ICON = "pack.png";

    private static final Logger LOGGER = Logger.getLogger(PackBuilder.class.getName());

    private PackBuilder() {
    }

    /**
     * Builds the artifact. {@code sources.get(0)} is the static pack (authoritative metadata); the
     * remaining sources contribute assets and, if present, metadata that is captured but not
     * applied.
     */
    public static PackArtifact build(List<PackSource> sources) {
        Objects.requireNonNull(sources, "sources");
        if (sources.isEmpty()) {
            throw new IllegalArgumentException("At least the static source is required");
        }

        PackSource staticSource = sources.get(0);
        byte[] staticMeta = staticSource.entriesView().get(METADATA);
        if (staticMeta == null) {
            throw new IllegalArgumentException(
                    "Static source '" + staticSource.name() + "' is missing " + METADATA);
        }

        byte[] secondaryMeta = null;
        List<PackSource> assetSources = new ArrayList<>(sources.size());
        for (int i = 0; i < sources.size(); i++) {
            PackSource source = sources.get(i);
            Map<String, byte[]> entries = new LinkedHashMap<>(source.entriesView());
            byte[] meta = entries.remove(METADATA);
            if (i > 0) {
                if (meta != null && secondaryMeta == null) {
                    secondaryMeta = meta;
                }
                entries.remove(PACK_ICON);
            }
            assetSources.add(new PackSource(source.name(), entries));
        }

        Map<String, byte[]> merged = PackMerger.merge(assetSources);
        merged.put(METADATA, PackMetadataMerger.merge(staticMeta, secondaryMeta, LOGGER));

        byte[] zip = zip(merged);
        return new PackArtifact(zip, PackArtifact.sha1Hex(zip), zip.length);
    }

    /** Writes the entries (already sorted by the merger's TreeMap) as a reproducible ZIP. */
    private static byte[] zip(Map<String, byte[]> entries) {
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out)) {
            zip.setLevel(Deflater.DEFAULT_COMPRESSION);
            for (var entry : entries.entrySet()) {
                ZipEntry zipEntry = new ZipEntry(entry.getKey());
                zipEntry.setTimeLocal(FIXED_TIME);
                zip.putNextEntry(zipEntry);
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new java.io.UncheckedIOException("Failed to build resource pack ZIP", e);
        }
        return out.toByteArray();
    }

    /** The static {@code pack.mcmeta} as bytes, for tests and callers that need the metadata. */
    public static byte[] staticMetadata(String description) {
        String escaped = description.replace("\\", "\\\\").replace("\"", "\\\"");
        return ("{\"pack\":{\"description\":\"" + escaped
                + "\",\"min_format\":[75,0],\"max_format\":[999,0]}}")
                .getBytes(StandardCharsets.UTF_8);
    }
}
