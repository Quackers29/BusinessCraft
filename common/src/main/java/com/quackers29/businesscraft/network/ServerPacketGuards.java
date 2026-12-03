package com.quackers29.businesscraft.network;

import com.quackers29.businesscraft.config.NetworkConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * Shared server-side security and input-validation guards for network packets.
 * Reach and admin level are server settings ({@link NetworkConfig}); the packet limits are fixed.
 */
public final class ServerPacketGuards {
    public static final int MAX_TOWN_NAME_LENGTH = 30;
    public static final int MAX_PACKET_STRING_LENGTH = 128;
    public static final int MAX_CONTRACT_PAGE_SIZE = 100;
    public static final int MAX_CONTRACT_PAGE_INDEX = 10_000;
    public static final int MAX_STORAGE_SLOT_INDEX = 64;
    public static final int MAX_ITEM_TRANSFER_COUNT = 64;
    public static final float MAX_BID_AMOUNT = 1_000_000.0f;

    private ServerPacketGuards() {
    }

    /** Configured maximum interaction reach in blocks. */
    public static double maxReachBlocks() {
        double configured = NetworkConfig.get().maxInteractionReach;
        return Double.isFinite(configured) && configured > 0.0D ? configured : 1.0D;
    }

    /** Squared maximum interaction reach in blocks^2. */
    public static double maxReachDistanceSqr() {
        double reach = maxReachBlocks();
        return reach * reach;
    }

    /** Squared Euclidean distance from a point to the centre of {@code pos}. */
    public static double distanceSqrToCentre(double x, double y, double z, BlockPos pos) {
        double dx = x - (pos.getX() + 0.5D);
        double dy = y - (pos.getY() + 0.5D);
        double dz = z - (pos.getZ() + 0.5D);
        return dx * dx + dy * dy + dz * dz;
    }

    /** True when a squared distance is within configured interaction reach. */
    public static boolean withinReachDistanceSqr(double distanceSqr) {
        return distanceSqr <= maxReachDistanceSqr();
    }

    /** True when the point is within configured interaction reach of {@code pos}. */
    public static boolean withinReach(double x, double y, double z, BlockPos pos) {
        return pos != null && distanceSqrToCentre(x, y, z, pos) <= maxReachDistanceSqr();
    }

    /** True when {@code player} is within configured interaction reach of {@code pos}. */
    public static boolean withinReach(ServerPlayer player, BlockPos pos) {
        return player != null && withinReach(player.getX(), player.getY(), player.getZ(), pos);
    }

    /**
     * True when the point can act on a platform: in reach of the Town Centre
     * or of the platform's kiosk (if present).
     */
    public static boolean withinPlatformReach(double x, double y, double z, BlockPos townPos, BlockPos kioskPos) {
        return withinReach(x, y, z, townPos) || withinReach(x, y, z, kioskPos);
    }

    /** True when {@code target} lies within {@code boundaryRadius} blocks of {@code townCentre}. */
    public static boolean withinTownBoundary(BlockPos target, BlockPos townCentre, int boundaryRadius) {
        if (target == null || townCentre == null || boundaryRadius < 0) {
            return false;
        }
        double radiusSqr = (double) boundaryRadius * (double) boundaryRadius;
        return target.distSqr(townCentre) <= radiusSqr;
    }

    /** Configured minimum permission level (0-4) required for admin/debug packets. */
    public static int adminPermissionLevel() {
        return clampInt(NetworkConfig.get().adminPermissionLevel, 0, 4);
    }

    /** True when {@code player} holds at least the configured admin permission level. */
    public static boolean hasAdminPermission(ServerPlayer player) {
        return player != null && player.hasPermissions(adminPermissionLevel());
    }

    /** Pure permission-level check matching {@link #hasAdminPermission(ServerPlayer)}. */
    public static boolean hasAdminPermission(int playerPermissionLevel) {
        return playerPermissionLevel >= adminPermissionLevel();
    }

    public static int maxTownNameLength() {
        return MAX_TOWN_NAME_LENGTH;
    }

    public static int maxPacketStringLength() {
        return MAX_PACKET_STRING_LENGTH;
    }

    public static int clampInt(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    public static int clampPageIndex(int page) {
        return clampInt(page, 0, MAX_CONTRACT_PAGE_INDEX);
    }

    public static int clampContractPageSize(int pageSize) {
        return clampInt(pageSize, 1, MAX_CONTRACT_PAGE_SIZE);
    }

    public static boolean isValidSlot(int slotId, int minSlot, int maxSlot) {
        return slotId >= minSlot && slotId <= maxSlot;
    }

    /**
     * Validates a storage packet slot index against {@link #MAX_STORAGE_SLOT_INDEX}.
     * When {@code allowRefreshSentinel} is true, {@code -1} is accepted as the full-refresh request sentinel.
     */
    public static boolean isValidStorageSlot(int slotId, boolean allowRefreshSentinel) {
        if (allowRefreshSentinel && slotId == -1) {
            return true;
        }
        return isValidSlot(slotId, 0, MAX_STORAGE_SLOT_INDEX);
    }

    /** True when {@code count} is positive and at most {@link #MAX_ITEM_TRANSFER_COUNT}. */
    public static boolean isValidItemCount(int count) {
        return count > 0 && count <= MAX_ITEM_TRANSFER_COUNT;
    }

    /** True when {@code amount} is finite, non-negative, and at most {@link #MAX_BID_AMOUNT}. */
    public static boolean isValidBidAmount(float amount) {
        return Float.isFinite(amount) && amount >= 0.0f && amount <= MAX_BID_AMOUNT;
    }

    /**
     * Trims and validates a player-supplied name. Rejects null, empty, over-length,
     * or strings containing ISO control characters.
     *
     * @return sanitized trimmed name, or {@code null} if invalid
     */
    public static String sanitizeName(String raw, int maxLen) {
        if (raw == null || maxLen < 1) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLen) {
            return null;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            if (Character.isISOControl(trimmed.charAt(i))) {
                return null;
            }
        }
        return trimmed;
    }

    /** Null-safe truncation to at most {@code maxLen} characters, stripping control characters. */
    public static String sanitizeBoundedText(String raw, int maxLen) {
        if (raw == null || maxLen <= 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder(Math.min(raw.length(), maxLen));
        for (int i = 0; i < raw.length() && sb.length() < maxLen; i++) {
            char c = raw.charAt(i);
            if (!Character.isISOControl(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * Reads a collection/map length prefix from {@code buf} and enforces
     * {@code 0 <= size <= buf.readableBytes()} (measured after the prefix).
     * Every element occupies at least one byte, so allocation is bounded by the real packet size
     * without imposing a fixed collection limit.
     * Throws {@link IllegalArgumentException} on out-of-range sizes so malformed
     * packets are rejected without allocating huge collections.
     */
    public static int readBoundedSize(FriendlyByteBuf buf) {
        int size = buf.readInt();
        int remaining = buf.readableBytes();
        if (size < 0 || size > remaining) {
            throw new IllegalArgumentException(
                    "Packet collection size " + size + " out of bounds [0, " + remaining + "]");
        }
        return size;
    }
}
