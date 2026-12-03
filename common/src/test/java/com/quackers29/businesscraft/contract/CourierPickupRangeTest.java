package com.quackers29.businesscraft.contract;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CourierPickupRangeTest {
    private static final BlockPos TOWN = new BlockPos(0, 64, 0);

    @Test
    void cargoIsCollectedOnlyInTheTownsDimensionAndWithinThePickupMargin() {
        BlockPos edge = new BlockPos(20 + ContractBoard.COURIER_PICKUP_MARGIN, 64, 0);
        assertTrue(ContractBoard.canCollectCargo("overworld", "overworld", edge, TOWN, 20));
        assertFalse(ContractBoard.canCollectCargo("overworld", "nether", TOWN, TOWN, 20));
        assertFalse(ContractBoard.canCollectCargo("overworld", "overworld", edge.east(), TOWN, 20));
    }
}
