package dev.laststand.pack;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackArtifactTest {

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void acceptsConsistentArtifact() {
        byte[] contents = bytes("pack");
        String sha1 = PackArtifact.sha1Hex(contents);
        PackArtifact artifact = new PackArtifact(contents, sha1, contents.length);
        assertEquals(sha1, artifact.sha1());
        assertEquals(contents.length, artifact.size());
    }

    @Test
    void rejectsIncorrectHash() {
        byte[] contents = bytes("pack");
        assertThrows(IllegalArgumentException.class,
                () -> new PackArtifact(contents, "deadbeef", contents.length));
    }

    @Test
    void rejectsIncorrectSize() {
        byte[] contents = bytes("pack");
        String sha1 = PackArtifact.sha1Hex(contents);
        assertThrows(IllegalArgumentException.class,
                () -> new PackArtifact(contents, sha1, 500));
    }

    @Test
    void accessorReturnsDefensiveCopy() {
        byte[] contents = bytes("pack");
        PackArtifact artifact =
                new PackArtifact(contents, PackArtifact.sha1Hex(contents), contents.length);
        byte[] first = artifact.contents();
        first[0] = 'X';
        assertArrayEquals(bytes("pack"), artifact.contents());
        assertTrue(artifact.size() > 0);
    }
}
