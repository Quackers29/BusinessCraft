package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.config.EconomyConfig;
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
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownGraphMetricsTest {
    @TempDir
    Path configDir;

    private ProductionTestEnv env;
    private boolean tradingBefore;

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
    }

    @AfterEach
    void tearDown() {
        EconomyConfig.get().tradingEnabled = tradingBefore;
        GlobalMarket.get().reset();
        env.close();
    }

    @Test
    void everyStatResolvesWithAValue() {
        Town town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Alpha");
        for (String id : TownGraphMetrics.statIds()) {
            GraphMetric metric = TownGraphMetrics.find(id);
            assertNotNull(metric, id);
            assertEquals(GraphCategory.STATS, metric.category());
            assertTrue(metric.allowZero());
            assertFalse(metric.hasGlobal());
            assertTrue(Float.isFinite(TownGraphMetrics.townValue(id, town)), id);
        }
        assertEquals(8, TownGraphMetrics.statIds().size());
        assertEquals("%", TownGraphMetrics.find(TownGraphMetrics.HAPPINESS).unitLabel());
        assertEquals("m", TownGraphMetrics.find(TownGraphMetrics.BORDER).unitLabel());
        assertEquals(town.getPopulation(), (long) TownGraphMetrics.townValue(TownGraphMetrics.POPULATION, town));
    }

    @Test
    void stockAndPricesResolveForResources() {
        EconomyConfig.get().tradingEnabled = true;
        GraphMetric stock = TownGraphMetrics.find("stock:wood");
        assertNotNull(stock);
        assertEquals(GraphCategory.STOCK, stock.category());
        GraphMetric price = TownGraphMetrics.find("price:wood");
        assertNotNull(price);
        assertTrue(price.hasGlobal());
        assertFalse(price.allowZero());
        assertNull(TownGraphMetrics.find("stock:money"), "the currency is a stat, not stock");
        assertNull(TownGraphMetrics.find("stock:nope"));
        assertNull(TownGraphMetrics.find("wood"), "old unprefixed ids are gone");
    }

    @Test
    void tradingOffHidesPricesButKeepsStatsAndStock() {
        EconomyConfig.get().tradingEnabled = false;
        Town town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Alpha");
        town.addResource("wood", 3);
        List<GraphMetric> catalog = TownGraphMetrics.catalog(town, GraphHistory.createForTest());

        assertNull(TownGraphMetrics.find("price:wood"));
        assertTrue(catalog.stream().noneMatch(m -> m.category() == GraphCategory.PRICES));
        assertTrue(catalog.stream().anyMatch(m -> m.id().equals("stock:wood")));
        assertTrue(catalog.stream().noneMatch(m -> m.id().equals("stock:iron")), "stock never held is not listed");
        assertEquals(8, catalog.stream().filter(m -> m.category() == GraphCategory.STATS).count());

        EconomyConfig.get().tradingEnabled = true;
        assertTrue(TownGraphMetrics.catalog(town, GraphHistory.createForTest()).stream()
                .anyMatch(m -> m.id().equals("price:wood")));
    }
}
