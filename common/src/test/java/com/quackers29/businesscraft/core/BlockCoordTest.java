package com.quackers29.businesscraft.core;

import com.quackers29.businesscraft.mc.McCoords;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BlockCoordTest {

    @Test
    void offsetAndDistance() {
        BlockCoord origin = new BlockCoord(1, 2, 3);
        assertEquals(new BlockCoord(4, 6, 3), origin.offset(3, 4, 0));
        assertEquals(25.0, origin.distSqr(origin.offset(3, 4, 0)));
        assertSame(origin, origin.offset(0, 0, 0));
    }

    @Test
    void distanceDoesNotOverflowForFarApartPositions() {
        double distance = new BlockCoord(-30_000_000, 0, 0).distSqr(new BlockCoord(30_000_000, 0, 0));
        assertEquals(3.6e15, distance);
    }

    @Test
    void convertsToAndFromBlockPos() {
        BlockPos pos = new BlockPos(-7, 64, 12);
        assertEquals(new BlockCoord(-7, 64, 12), McCoords.coord(pos));
        assertEquals(pos, McCoords.pos(McCoords.coord(pos)));
        assertNull(McCoords.coord(null));
        assertNull(McCoords.pos(null));
    }

    @Test
    void mutablePositionsAreCopied() {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(1, 1, 1);
        BlockCoord coord = McCoords.coord(pos);
        pos.set(9, 9, 9);
        assertEquals(new BlockCoord(1, 1, 1), coord);
    }
}
