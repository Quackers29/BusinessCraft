package com.quackers29.businesscraft.network;

/**
 * Network compatibility rule shared by both loaders: client and server must run the same
 * BusinessCraft version. Packet layouts change between beta builds, so any other pairing
 * would fail later with decode errors instead of a clear message at login.
 *
 * <p>Forge uses {@link #of(String)} as its channel protocol version. Fabric has no channel
 * version check, so it runs a login-phase handshake and uses the messages below.
 */
public final class NetworkVersion {
    /** Used when the loader cannot report the mod version. */
    public static final String UNKNOWN = "unknown";

    /** Upper bound for the version string sent during the Fabric login handshake. */
    public static final int MAX_LENGTH = 64;

    private NetworkVersion() {
    }

    /** The protocol version for a mod version: the trimmed version, or {@link #UNKNOWN} if blank. */
    public static String of(String modVersion) {
        if (modVersion == null) {
            return UNKNOWN;
        }
        String trimmed = modVersion.trim();
        if (trimmed.isEmpty()) {
            return UNKNOWN;
        }
        return trimmed.length() > MAX_LENGTH ? trimmed.substring(0, MAX_LENGTH) : trimmed;
    }

    /** True when a client on {@code clientVersion} may join a server on {@code serverVersion}. */
    public static boolean compatible(String serverVersion, String clientVersion) {
        return of(serverVersion).equals(of(clientVersion));
    }

    /** Disconnect text for a client running a different BusinessCraft version. */
    public static String mismatchMessage(String serverVersion, String clientVersion) {
        return "BusinessCraft version mismatch: the server runs " + of(serverVersion)
                + " and you have " + of(clientVersion) + ". Install the same version as the server.";
    }

    /** Disconnect text for a client without BusinessCraft. */
    public static String missingMessage(String serverVersion) {
        return "This server requires BusinessCraft " + of(serverVersion) + ".";
    }
}
