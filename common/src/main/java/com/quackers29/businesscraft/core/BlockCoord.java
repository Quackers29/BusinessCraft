package com.quackers29.businesscraft.core;

/** An integer block position with no Minecraft dependency. */
public record BlockCoord(int x, int y, int z) {
    public static final BlockCoord ZERO = new BlockCoord(0, 0, 0);

    public BlockCoord offset(int dx, int dy, int dz) {
        return dx == 0 && dy == 0 && dz == 0 ? this : new BlockCoord(x + dx, y + dy, z + dz);
    }

    /** Squared straight-line distance; computed in doubles so far-apart positions do not overflow. */
    public double distSqr(BlockCoord other) {
        double dx = (double) x - other.x;
        double dy = (double) y - other.y;
        double dz = (double) z - other.z;
        return dx * dx + dy * dy + dz * dz;
    }
}
