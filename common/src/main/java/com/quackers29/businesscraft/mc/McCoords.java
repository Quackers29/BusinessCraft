package com.quackers29.businesscraft.mc;

import com.quackers29.businesscraft.core.BlockCoord;
import net.minecraft.core.BlockPos;

/** Converts between {@link BlockCoord} and Minecraft's {@link BlockPos}. Both directions pass null through. */
public final class McCoords {
    private McCoords() {
    }

    public static BlockCoord coord(BlockPos pos) {
        return pos == null ? null : new BlockCoord(pos.getX(), pos.getY(), pos.getZ());
    }

    public static BlockPos pos(BlockCoord coord) {
        return coord == null ? null : new BlockPos(coord.x(), coord.y(), coord.z());
    }
}
