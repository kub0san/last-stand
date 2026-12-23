package dev.laststand.pack;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * The finished, immutable resource pack: the ZIP bytes, their SHA-1, and the size.
 *
 * <p>The three values must always agree, so the constructor validates the supplied hash and size
 * against the contents — an inconsistent artifact cannot be constructed. Contents are cloned on
 * the way in and out so a caller cannot mutate the served bytes.</p>
 *
 * <p>Ported from shenanigans-core's {@code ResourcePackArtifact} (kub0san/shenanigans-core,
 * GPL-3.0).</p>
 */
public record PackArtifact(byte[] contents, String sha1, long size) {

    public PackArtifact {
        contents = contents.clone();
        Objects.requireNonNull(sha1, "sha1");
        if (size != contents.length) {
            throw new IllegalArgumentException(
                    "size " + size + " does not match contents length " + contents.length);
        }
        String expected = sha1Hex(contents);
        if (!expected.equalsIgnoreCase(sha1)) {
            throw new IllegalArgumentException(
                    "sha1 " + sha1 + " does not match contents hash " + expected);
        }
    }

    /** Computes the SHA-1 hex of the given bytes (the artifact's authoritative hash). */
    public static String sha1Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public byte[] contents() {
        return contents.clone();
    }

    /** Internal zero-copy access for the pack server; callers must not mutate the array. */
    byte[] contentsInternal() {
        return contents;
    }
}
