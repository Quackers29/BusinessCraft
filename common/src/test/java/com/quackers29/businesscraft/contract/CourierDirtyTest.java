package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.data.RewardSource;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: courier cargo put on the seller's board was never saved. */
class CourierDirtyTest {

    @TempDir
    Path tempDir;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void courierCargo_flagsTheSellerTown() {
        try (ProductionTestEnv env = ProductionTestEnv.install(tempDir)) {
            env.loadBundledItems();
            Town seller = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Seller");
            SellContract contract = new SellContract(seller.getId(), "Seller", 60_000L, "iron", 3, 1f);
            contract.setWinningTown(UUID.randomUUID(), "Dest");
            int revision = seller.getRevision();

            ContractBoard.headless(id -> seller).grantCourierCargo(seller, contract, UUID.randomUUID(), "Dest");

            assertFalse(seller.getPaymentBoard().getRewardsBySource(RewardSource.COURIER_PICKUP).isEmpty());
            assertTrue(seller.getRevision() > revision);
        }
    }
}
