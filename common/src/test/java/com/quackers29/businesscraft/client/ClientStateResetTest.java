package com.quackers29.businesscraft.client;

import com.quackers29.businesscraft.client.render.world.ClientTownIndicatorCache;
import com.quackers29.businesscraft.client.render.world.VisualizationManager;
import com.quackers29.businesscraft.network.packets.ui.ClientTownMapCache;
import com.quackers29.businesscraft.network.packets.ui.TownMapDataResponsePacket;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.viewmodel.MarketViewModel;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import com.quackers29.businesscraft.ui.managers.TownDataCacheManager;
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
        market.setPrices(Map.of("wood", 7.5f));

        ClientStateReset.clearAll();

        assertNull(market.getMarketViewModel());
        assertEquals(1.0f, market.getPrice("wood"));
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
        TownDataCacheManager.updateTradingViewModel(new TradingViewModel(Map.of(), "Emerald", "now"));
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
}
