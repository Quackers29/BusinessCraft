package com.quackers29.businesscraft.client;

import com.quackers29.businesscraft.client.render.world.ClientTownIndicatorCache;
import com.quackers29.businesscraft.client.render.world.VisualizationManager;
import com.quackers29.businesscraft.network.packets.ui.ClientMarketGraphCache;
import com.quackers29.businesscraft.network.packets.ui.ClientTownMapCache;
import com.quackers29.businesscraft.network.packets.ui.MarketGraphCatalogPacket;
import com.quackers29.businesscraft.network.packets.ui.TownMapDataResponsePacket;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.viewmodel.MarketViewModel;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import com.quackers29.businesscraft.data.cache.TownDataCacheManager;
import com.quackers29.businesscraft.ui.screens.TownTabMemory;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ClientStateResetTest {

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void clearAllRunsEveryRegisteredCallback() {
        AtomicInteger first = new AtomicInteger();
        AtomicInteger second = new AtomicInteger();
        ClientStateReset.register("test-first", () -> {
            first.incrementAndGet();
            throw new IllegalStateException("a failing cache must not block the others");
        });
        ClientStateReset.register("test-second", second::incrementAndGet);

        ClientStateReset.clearAll();

        assertEquals(1, first.get());
        assertEquals(1, second.get());
        ClientStateReset.register("test-first", () -> { });
    }

    @Test
    void clearAllEmptiesClientGlobalMarket() {
        ClientGlobalMarket market = ClientGlobalMarket.get();
        market.setMarketViewModel(new MarketViewModel(Map.of(), "stale", 0));

        ClientStateReset.clearAll();

        assertNull(market.getMarketViewModel());
    }

    @Test
    void clearAllEmptiesClientMarketGraphCache() {
        ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
        cache.applyCatalog(new MarketGraphCatalogPacket(BlockPos.ZERO, "Old World", "Emerald", 1000L,
                List.of(new MarketGraphCatalogPacket.ItemSummary("wood", "minecraft:oak_log", "Oak Log", 0.25f, 0.25f))));

        ClientStateReset.clearAll();

        assertFalse(cache.hasCatalogFor(BlockPos.ZERO));
        assertTrue(cache.getItems().isEmpty());
    }

    @Test
    void clearAllEmptiesClientTownMapCache() {
        ClientTownMapCache cache = ClientTownMapCache.getInstance();
        UUID town = UUID.randomUUID();
        cache.updateTownData(Map.of(town, new TownMapDataResponsePacket.TownMapInfo(
                town, "Old World", BlockPos.ZERO, 5, 1)));
        cache.updateTownPlatformData(town, Map.of());

        ClientStateReset.clearAll();

        assertFalse(cache.hasData());
        assertFalse(cache.hasTownPlatformData(town));
    }

    @Test
    void clearAllEmptiesTownDataCacheManagerSharedCaches() {
        TownDataCacheManager.updateTradingViewModel(new TradingViewModel(Map.of(), Map.of(), "Emerald", "now",
                TradingViewModel.Desk.EMPTY, TradingViewModel.Budget.NONE,
                com.quackers29.businesscraft.economy.TradeSpread.STANDARD));
        TownDataCacheManager.updateContractList("auction", List.of(), 0, 10, 0, false, 1L);
        TownDataCacheManager.updateContractDetail(null, 1L);

        ClientStateReset.clearAll();

        assertNull(TownDataCacheManager.getTradingViewModel());
        assertNull(TownDataCacheManager.getContractListCache("auction"));
        assertNull(TownDataCacheManager.getContractDetailCache());
    }

    @Test
    void clearAllEmptiesTownIndicatorCache() {
        ClientTownIndicatorCache cache = ClientTownIndicatorCache.get();
        BlockPos pos = new BlockPos(1, 64, 1);
        cache.track(pos);
        cache.updateBoundaryRadius(pos, 80);

        ClientStateReset.clearAll();

        assertEquals(0, cache.size());
        assertEquals(0, cache.getBoundaryRadius(pos));
    }

    @Test
    void clearAllDropsActiveVisualizations() {
        VisualizationManager manager = VisualizationManager.getInstance();
        manager.showVisualization(VisualizationManager.TYPE_PLATFORM, BlockPos.ZERO, null);

        ClientStateReset.clearAll();

        assertEquals(0, manager.getActiveCount(VisualizationManager.TYPE_PLATFORM));
    }
    @Test
    void clearAllForgetsTheLastTownTab() {
        TownTabMemory.remember("settings");

        ClientStateReset.clearAll();

        assertEquals(TownTabMemory.DEFAULT_TAB, TownTabMemory.get());
    }

    @Test
    void clearAllHidesAndEmptiesTownDebugOverlay() {
        TownDebugOverlay.show();
        TownDebugOverlay.setTownData(new java.util.ArrayList<>(List.of(new TownDebugOverlay.TownDebugData(
                "id", "Old World", "0, 64, 0", 5, true, true, 0))));

        ClientStateReset.clearAll();

        assertFalse(TownDebugOverlay.isVisible());
        assertEquals(0, TownDebugOverlay.townCount());
    }

    @Test
    void clearLevelStateEndsPlatformPathEditing() {
        PlatformPathKeyHandler.setActivePlatform(BlockPos.ZERO, UUID.randomUUID());

        ClientStateReset.clearLevelState();

        assertFalse(PlatformPathKeyHandler.isActive());
    }

    @Test
    void clearLevelStateRunsOnlyLevelCallbacks() {
        AtomicInteger session = new AtomicInteger();
        AtomicInteger level = new AtomicInteger();
        ClientStateReset.register("test-session", session::incrementAndGet);
        ClientStateReset.registerLevel("test-level", level::incrementAndGet);

        ClientStateReset.clearLevelState();

        assertEquals(0, session.get());
        assertEquals(1, level.get());

        ClientStateReset.clearAll();

        assertEquals(1, session.get());
        assertEquals(2, level.get());
        ClientStateReset.register("test-session", () -> { });
        ClientStateReset.registerLevel("test-level", () -> { });
    }

    @Test
    void clearLevelStateLeavesSessionCachesAndClearsRenderState() {
        ClientGlobalMarket market = ClientGlobalMarket.get();
        market.setMarketViewModel(new MarketViewModel(Map.of(), "stale", 0));

        ClientTownMapCache townMap = ClientTownMapCache.getInstance();
        UUID town = UUID.randomUUID();
        townMap.updateTownData(Map.of(town, new TownMapDataResponsePacket.TownMapInfo(
                town, "Old World", BlockPos.ZERO, 5, 1)));
        townMap.updateTownPlatformData(town, Map.of());

        TownDataCacheManager.updateTradingViewModel(new TradingViewModel(Map.of(), Map.of(), "Emerald", "now",
                TradingViewModel.Desk.EMPTY, TradingViewModel.Budget.NONE,
                com.quackers29.businesscraft.economy.TradeSpread.STANDARD));
        TownDataCacheManager.updateContractList("auction", List.of(), 0, 10, 0, false, 1L);

        ClientTownIndicatorCache indicators = ClientTownIndicatorCache.get();
        BlockPos pos = new BlockPos(1, 64, 1);
        indicators.track(pos);
        indicators.updateBoundaryRadius(pos, 80);

        VisualizationManager manager = VisualizationManager.getInstance();
        manager.showVisualization(VisualizationManager.TYPE_PLATFORM, BlockPos.ZERO, null);

        ClientStateReset.clearLevelState();

        assertNotNull(market.getMarketViewModel());
        assertTrue(townMap.hasData());
        assertTrue(townMap.hasTownPlatformData(town));
        assertNotNull(TownDataCacheManager.getTradingViewModel());
        assertNotNull(TownDataCacheManager.getContractListCache("auction"));

        assertEquals(0, indicators.size());
        assertEquals(0, indicators.getBoundaryRadius(pos));
        assertEquals(0, manager.getActiveCount(VisualizationManager.TYPE_PLATFORM));

        ClientStateReset.clearAll();
        assertNull(market.getMarketViewModel());
        assertFalse(townMap.hasData());
    }
}
