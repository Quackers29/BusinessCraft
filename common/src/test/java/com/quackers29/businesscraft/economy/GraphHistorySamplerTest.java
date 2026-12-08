package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GraphHistorySamplerTest {
    private static final long INTERVAL = 60L * HistoryTime.TICKS_PER_SECOND;

    @TempDir
    Path configDir;

    private ProductionTestEnv env;
    private boolean tradingBefore;
    private int sampleSecondsBefore;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(configDir);
        env.loadBundledRegistries();
        GlobalMarket.get().reset();
        tradingBefore = EconomyConfig.get().tradingEnabled;
        sampleSecondsBefore = GeneralConfig.get().historySampleSeconds;
    }

    @AfterEach
    void tearDown() {
        EconomyConfig.get().tradingEnabled = tradingBefore;
        GeneralConfig.get().historySampleSeconds = sampleSecondsBefore;
        GlobalMarket.get().reset();
        env.close();
    }

    private static Map<UUID, Town> towns(Town... towns) {
        Map<UUID, Town> out = new LinkedHashMap<>();
        for (Town town : towns) {
            out.put(town.getId(), town);
        }
        return out;
    }

    private static Town town(String name) {
        return new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), name);
    }

    @Test
    void dueOncePerInterval() {
        assertTrue(GraphHistorySampler.isDue(GraphHistory.NO_SAMPLE_TICK, 0L, INTERVAL));
        assertFalse(GraphHistorySampler.isDue(1000L, 1000L + INTERVAL - 1, INTERVAL));
        assertTrue(GraphHistorySampler.isDue(1000L, 1000L + INTERVAL, INTERVAL));
        assertTrue(GraphHistorySampler.isDue(5000L, 10L, INTERVAL), "a clock that went back samples at once");
    }

    @Test
    void intervalFollowsConfig() {
        GeneralConfig.get().historySampleSeconds = 15;
        assertEquals(300L, GraphHistorySampler.intervalTicks());
        GeneralConfig.get().historySampleSeconds = 60;
        assertEquals(1_200L, GraphHistorySampler.intervalTicks());
    }

    @Test
    void recordsStatsAndStockWithTradingOff() {
        EconomyConfig.get().tradingEnabled = false;
        GraphHistory history = GraphHistory.createForTest();
        Town town = town("Alpha");
        town.addResource("wood", 40);

        assertTrue(GraphHistorySampler.sample(history, 1_200L, towns(town), INTERVAL));
        assertFalse(GraphHistorySampler.sample(history, 1_300L, towns(town), INTERVAL), "not due yet");

        for (String stat : TownGraphMetrics.statIds()) {
            assertNotNull(history.townSeries(town.getId(), stat), stat);
        }
        assertEquals(40f, history.townSeries(town.getId(), "stock:wood").latest().price());
        assertNull(history.townSeries(town.getId(), "stock:iron"), "no line for stock never held");
        assertNull(history.townSeries(town.getId(), "price:wood"), "no prices while trading is off");
        assertTrue(history.getGlobalSeries().isEmpty());
        assertEquals(1_200L, history.getLastSampleTick());
    }

    @Test
    void recordsPricesWithTradingOn() {
        EconomyConfig.get().tradingEnabled = true;
        GraphHistory history = GraphHistory.createForTest();
        Town town = town("Alpha");

        GraphHistorySampler.sample(history, 0L, towns(town), INTERVAL);

        assertNotNull(history.globalSeries("price:wood"));
        assertNotNull(history.townSeries(town.getId(), "price:wood"));
        assertNull(history.globalSeries("price:money"), "the currency has no price line");
    }

    @Test
    void stockLineContinuesAtZeroOnceStarted() {
        GraphHistory history = GraphHistory.createForTest();
        Town town = town("Alpha");
        town.addResource("iron", 5);
        GraphHistorySampler.sample(history, 0L, towns(town), INTERVAL);
        town.addResource("iron", -5);
        GraphHistorySampler.sample(history, INTERVAL, towns(town), INTERVAL);

        TieredHistoryBuffer iron = history.townSeries(town.getId(), "stock:iron");
        assertEquals(2, iron.samples().size());
        assertEquals(0f, iron.latest().price());
    }

    @Test
    void prunesRemovedTowns() {
        GraphHistory history = GraphHistory.createForTest();
        Town kept = town("Kept");
        Town gone = town("Gone");
        GraphHistorySampler.sample(history, 0L, towns(kept, gone), INTERVAL);
        GraphHistorySampler.sample(history, INTERVAL, towns(kept), INTERVAL);
        assertEquals(1, history.townCount());
    }
}
