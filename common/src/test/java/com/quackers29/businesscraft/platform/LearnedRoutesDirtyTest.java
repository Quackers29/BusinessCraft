package com.quackers29.businesscraft.platform;

import com.quackers29.businesscraft.data.codec.PlatformCodec;
import com.quackers29.businesscraft.town.data.PlatformManager;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: learned routes were lost on restart because nothing flagged the block entity. */
class LearnedRoutesDirtyTest {

    @Test
    void learningReportsChanges_onNewAndReloadedPlatforms() {
        AtomicInteger changes = new AtomicInteger();
        PlatformManager manager = new PlatformManager();
        manager.setChangeCallback(changes::incrementAndGet);
        UUID id = manager.addInterfacePlatform(new BlockPos(0, 64, 0));
        assertLearningNotifies(manager.getPlatform(id), changes);

        CompoundTag tag = new CompoundTag();
        PlatformCodec.writeList(manager, tag);
        PlatformManager reloaded = new PlatformManager();
        reloaded.setChangeCallback(changes::incrementAndGet);
        PlatformCodec.readList(reloaded, tag);
        assertLearningNotifies(reloaded.getPlatform(id), changes);
    }

    private static void assertLearningNotifies(Platform platform, AtomicInteger changes) {
        PlatformLearnedRoutes routes = platform.getLearnedRoutes();
        UUID destination = UUID.randomUUID();

        int before = changes.get();
        routes.recordSuccess(destination, 100, 2.0, 50, 8, 0.01);
        assertEquals(before + 1, changes.get());
        routes.applyDecay(200, 1000, 1, 0.01);
        assertEquals(before + 2, changes.get());
        routes.recordFailure(destination, 200, 0.5, 8, 0.01);
        assertEquals(before + 3, changes.get());
        routes.removeDestination(destination);
        assertEquals(before + 4, changes.get());
    }
}
