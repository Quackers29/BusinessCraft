package com.quackers29.businesscraft.network;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link NetworkVersion}: version normalising, the same-version rule, and the
 * disconnect messages.
 */
class NetworkVersionTest {

    @Test
    void ofTrimsVersion() {
        assertEquals("0.9.0-alpha31", NetworkVersion.of("  0.9.0-alpha31 "));
    }

    @Test
    void ofFallsBackToUnknownForNullOrBlank() {
        assertEquals(NetworkVersion.UNKNOWN, NetworkVersion.of(null));
        assertEquals(NetworkVersion.UNKNOWN, NetworkVersion.of(""));
        assertEquals(NetworkVersion.UNKNOWN, NetworkVersion.of("   "));
    }

    @Test
    void ofCapsLength() {
        String longVersion = "1".repeat(NetworkVersion.MAX_LENGTH + 10);
        assertEquals(NetworkVersion.MAX_LENGTH, NetworkVersion.of(longVersion).length());
    }

    @Test
    void sameVersionIsCompatible() {
        assertTrue(NetworkVersion.compatible("0.9.0-alpha31", "0.9.0-alpha31"));
        assertTrue(NetworkVersion.compatible("0.9.0-alpha31", " 0.9.0-alpha31"));
    }

    @Test
    void differentVersionIsNotCompatible() {
        assertFalse(NetworkVersion.compatible("0.9.0-alpha31", "0.9.0-alpha30"));
        assertFalse(NetworkVersion.compatible("0.9.0-beta", "0.9.0-beta.1"));
    }

    @Test
    void unknownOnlyMatchesUnknown() {
        assertTrue(NetworkVersion.compatible(null, ""));
        assertFalse(NetworkVersion.compatible(null, "0.9.0-alpha31"));
    }

    @Test
    void messagesNameBothVersions() {
        String mismatch = NetworkVersion.mismatchMessage("0.9.0-alpha31", "0.9.0-alpha30");
        assertTrue(mismatch.contains("0.9.0-alpha31"));
        assertTrue(mismatch.contains("0.9.0-alpha30"));
        assertTrue(NetworkVersion.missingMessage("0.9.0-alpha31").contains("0.9.0-alpha31"));
    }
}
