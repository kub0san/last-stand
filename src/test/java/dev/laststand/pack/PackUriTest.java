package dev.laststand.pack;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression: an automatically advertised resource-pack URL must never point at a
 * loopback/wildcard address, and invalid configuration must fail fast in the pure
 * resolver rather than escaping enable() during plugin startup. An explicitly configured
 * host is honored as-is (loopback included) so the pack can be tested locally.
 */
class PackUriTest {

    @Test
    void explicitReachableHostIsAdvertised() {
        URI uri = PackManager.resolveAdvertisedUri("play.example.com", 8123, "0.0.0.0");
        assertEquals("http://play.example.com:8123/laststand-resource-pack.zip", uri.toString());
    }

    @Test
    void blankHostFallsBackToReachableBindAddress() {
        URI uri = PackManager.resolveAdvertisedUri("", 8123, "10.0.0.5");
        assertEquals("http://10.0.0.5:8123/laststand-resource-pack.zip", uri.toString());
    }

    @Test
    void explicitlyConfiguredLoopbackIsHonored() {
        // Deliberate deviation from upstream: an admin opting into loopback is trusted (local testing).
        assertEquals("http://127.0.0.1:8123/laststand-resource-pack.zip",
                PackManager.resolveAdvertisedUri("127.0.0.1", 8123, "10.0.0.5").toString());
        assertEquals("http://localhost:8123/laststand-resource-pack.zip",
                PackManager.resolveAdvertisedUri("localhost", 8123, "10.0.0.5").toString());
    }

    @Test
    void configuredWildcardIsStillRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> PackManager.resolveAdvertisedUri("0.0.0.0", 8123, "10.0.0.5"));
        assertThrows(IllegalArgumentException.class,
                () -> PackManager.resolveAdvertisedUri("::", 8123, "10.0.0.5"));
    }

    @Test
    void loopbackOrWildcardBindIsRejectedWhenNoHostConfigured() {
        assertThrows(IllegalArgumentException.class,
                () -> PackManager.resolveAdvertisedUri("", 8123, "127.0.0.1"));
        assertThrows(IllegalArgumentException.class,
                () -> PackManager.resolveAdvertisedUri("  ", 8123, "0.0.0.0"));
        assertThrows(IllegalArgumentException.class,
                () -> PackManager.resolveAdvertisedUri(null, 8123, "::1"));
    }

    @Test
    void invalidPortIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> PackManager.resolveAdvertisedUri("play.example.com", 0, "0.0.0.0"));
        assertThrows(IllegalArgumentException.class,
                () -> PackManager.resolveAdvertisedUri("play.example.com", 65536, "0.0.0.0"));
    }

    @Test
    void configuredHostStillWinsOverDetection() {
        assertEquals("play.example.com", PackManager.chooseAdvertisedHost(
                " play.example.com ", "0.0.0.0", List.of("192.168.1.50")));
    }

    @Test
    void reachableBindIsUsedWithoutDetection() {
        assertEquals("10.0.0.5", PackManager.chooseAdvertisedHost(
                "", "10.0.0.5", List.of("192.168.1.50")));
    }

    @Test
    void wildcardBindFallsBackToADetectedSiteLocalAddress() {
        String host = PackManager.chooseAdvertisedHost(
                "", "0.0.0.0", List.of("127.0.0.1", "0.0.0.0", "203.0.113.9", "192.168.1.50"));
        assertEquals("192.168.1.50", host);
        assertEquals("http://192.168.1.50:8123/laststand-resource-pack.zip",
                PackManager.resolveAdvertisedUri(host, 8123, "0.0.0.0").toString());
    }

    @Test
    void publicAddressIsUsedWhenNoSiteLocalExists() {
        assertEquals("203.0.113.9", PackManager.pickReachableHost(
                List.of("203.0.113.9", "198.51.100.2")));
    }

    @Test
    void loopbackLinkLocalAndWildcardCandidatesAreIgnored() {
        assertNull(PackManager.pickReachableHost(
                List.of("127.0.0.1", "169.254.3.4", "0.0.0.0", "::1", "100.64.0.1")));
    }

    @Test
    void detectedHostProducesAUsableUri() {
        // Fixed candidates: real interfaces differ by CI host, the resolver contract does not.
        String detected = PackManager.pickReachableHost(
                List.of("127.0.0.1", "192.168.1.50"));
        assertEquals("192.168.1.50", detected);
        assertEquals("http://192.168.1.50:8123/laststand-resource-pack.zip",
                PackManager.resolveAdvertisedUri(detected, 8123, "0.0.0.0").toString());
    }

    @Test
    void bindHostMatchesAdvertisedWhenAdvertisedIsLocal() {
        // A local advertised host is bound directly (no wildcard).
        assertEquals("192.168.1.50", PackManager.chooseBindHost(
                "192.168.1.50", "", List.of("192.168.1.50")));
        assertEquals("127.0.0.1", PackManager.chooseBindHost(
                "127.0.0.1", "", List.of("192.168.1.50")));
    }

    @Test
    void publicAdvertisedHostBindsToALocalAddress() {
        // A public NAT address is not on any interface and cannot be bound; fall back to a
        // detected local interface while the public host stays advertised in the URL.
        assertEquals("192.168.1.50", PackManager.chooseBindHost(
                "136.158.60.75", "", List.of("192.168.1.50")));
    }

    @Test
    void bindHostFallsBackToConfiguredBindThenWildcard() {
        // A configured bind IP wins only when it is a real local interface.
        assertEquals("10.0.0.5", PackManager.chooseBindHost(
                "136.158.60.75", "10.0.0.5", List.of("10.0.0.5", "192.168.1.50")));
        // Nothing local at all: last-resort wildcard bind.
        assertEquals("0.0.0.0", PackManager.chooseBindHost(
                "136.158.60.75", "", List.of()));
    }

    @Test
    void autoDetectionIsUsedOnlyWhenHostAndBindAreUnsetOrLoopback() {
        assertTrue(PackManager.isAutoDetected("", "0.0.0.0"));
        assertTrue(PackManager.isAutoDetected(null, "127.0.0.1"));
        assertTrue(PackManager.isAutoDetected("  ", ""));
        assertFalse(PackManager.isAutoDetected("play.example.com", "0.0.0.0"));
        assertFalse(PackManager.isAutoDetected("", "10.0.0.5"));
    }

    @Test
    void containerOrStrictConfigRefusesAutoDetection() {
        assertTrue(PackManager.requiresExplicitHost(true, true, false),
                "containers must not auto-advertise private bridge addresses");
        assertTrue(PackManager.requiresExplicitHost(true, false, true),
                "strict mode must refuse auto-detection on NATed hosts");
        assertFalse(PackManager.requiresExplicitHost(true, false, false),
                "LAN hosts still allow auto-detection");
    }

    @Test
    void explicitHostOrBindBypassesStrictHostRequirement() {
        assertFalse(PackManager.requiresExplicitHost(
                PackManager.isAutoDetected("play.example.com", "0.0.0.0"), true, true));
        assertFalse(PackManager.requiresExplicitHost(
                PackManager.isAutoDetected("", "203.0.113.9"), true, true));
    }

    @Test
    void privateIpv4DetectionCoversRfc1918Only() {
        assertTrue(PackManager.isPrivateIpv4("10.0.0.5"));
        assertTrue(PackManager.isPrivateIpv4("172.18.0.14"));
        assertTrue(PackManager.isPrivateIpv4("192.168.1.50"));
        assertFalse(PackManager.isPrivateIpv4("203.0.113.9"));
        assertFalse(PackManager.isPrivateIpv4("127.0.0.1"));
        assertFalse(PackManager.isPrivateIpv4("169.254.3.4"));
        assertFalse(PackManager.isPrivateIpv4("play.example.com"));
    }
}
