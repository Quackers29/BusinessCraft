package com.quackers29.businesscraft.event;

import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.MarketPriceHistory;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: server-side statics survived world and dimension unloads. */
class WorldStateResetTest {

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @AfterEach
    void tearDown() {
        GlobalMarket.get().unload();
        MarketPriceHistory.get().unload();
        PlatformPathSessions.clearAll();
        TownManager.clearInstances();
    }

    @Test
    void serverStop_clearsStaticsWithoutDirtyingTheSavedMarket() {
        AtomicInteger dirtied = new AtomicInteger();
        GlobalMarket.get().setDirtyCallback(dirtied::incrementAndGet);
        MarketPriceHistory.get().setDirtyCallback(dirtied::incrementAndGet);
        GlobalMarket.get().setPrice("wood", 4f);
        MarketPriceHistory.get().recordGlobal("wood", 1000L, 4f);
        MarketPriceHistory.get().recordTown(UUID.randomUUID(), "wood", 1000L, 4.2f);
        UUID player = UUID.randomUUID();
        PlatformPathSessions.begin(player, Level.OVERWORLD, BlockPos.ZERO, UUID.randomUUID());
        TownManager.createHeadless();
        dirtied.set(0);

        WorldStateReset.onServerStopped();
        assertEquals(0, dirtied.get());
        GlobalMarket.get().setPrice("wood", 2f);
        MarketPriceHistory.get().recordGlobal("wood", 2000L, 2f);

        assertEquals(0, dirtied.get(), "the old world's save callback is dropped");
        assertTrue(MarketPriceHistory.get().getTownSeriesMap().isEmpty());
        assertEquals(1, MarketPriceHistory.get().getGlobalSeries("wood").size(),
                "old world history was cleared before new write");
        assertNull(PlatformPathSessions.get(player));
        assertTrue(TownManager.getAllInstances().isEmpty());
    }

    @Test
    void dimensionUnload_dropsItsManagerAndPathSessions() {
        ResourceKey<Level> pocket = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("test", "pocket"));
        UUID inPocket = UUID.randomUUID();
        UUID inOverworld = UUID.randomUUID();
        PlatformPathSessions.begin(inPocket, pocket, BlockPos.ZERO, UUID.randomUUID());
        PlatformPathSessions.begin(inOverworld, Level.OVERWORLD, BlockPos.ZERO, UUID.randomUUID());
        TownManager.createHeadless(); // registered under the null level

        PlatformPathSessions.clearDimension(pocket);
        TownManager.evict(null);

        assertNull(PlatformPathSessions.get(inPocket));
        assertNotNull(PlatformPathSessions.get(inOverworld));
        assertTrue(TownManager.getAllInstances().isEmpty());
    }
}
