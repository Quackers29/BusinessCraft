package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Buffered arrivals must be paid out on unload or shutdown, before the batch timeout. */
class VisitBufferFlushTest {
    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void flushPaysFreshArrivalsOnce(@TempDir Path dir) {
        try (ProductionTestEnv env = ProductionTestEnv.install(dir)) {
            Town town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Destination");
            UUID origin = UUID.randomUUID();
            VisitBuffer buffer = new VisitBuffer();
            buffer.addVisitor(origin, new BlockPos(2000, 64, 0));
            buffer.updateVisitorDistance(origin, 2000);
            assertFalse(buffer.shouldProcess(), "still inside the batch window");
            VisitorProcessingHelper helper = new VisitorProcessingHelper();

            helper.flushVisitBuffer(buffer, town, null, town.getPosition());
            helper.flushVisitBuffer(buffer, town, null, town.getPosition());

            assertEquals(0, buffer.getVisitorCount());
            List<RewardEntry> rewards = town.getPaymentBoard().getUnclaimedRewards();
            assertEquals(1, rewards.size());
            assertTrue(rewards.get(0).getRewards().stream().anyMatch(s -> s.is(Items.EMERALD)));
            assertEquals(1, town.getTotalTouristsArrived());
        }
    }
}
