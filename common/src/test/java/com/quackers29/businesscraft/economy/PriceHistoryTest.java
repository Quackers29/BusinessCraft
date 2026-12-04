package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.data.codec.MarketCodec;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceHistoryTest {
    @TempDir
    Path configDir;

    private ProductionTestEnv env;
    private final GlobalMarket market = GlobalMarket.get();

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(configDir);
        env.loadBundledRegistries();
        market.reset();
    }

    @AfterEach
    void tearDown() {
        market.reset();
        env.close();
    }

    @Test
    void oneSampleAnHourIsKeptForSevenDays() {
        for (long time = 0; time <= GlobalMarket.SAMPLE_INTERVAL_TICKS * 200; time += 500) {
            market.advanceTo(time);
        }
        var history = market.getHistory();

        assertEquals(GlobalMarket.MAX_SAMPLES, history.size());
        assertEquals(GlobalMarket.SAMPLE_INTERVAL_TICKS * 200, history.get(history.size() - 1).gameTime());
        assertEquals(market.getPrice("wood"), history.get(0).prices().get("wood"));

        CompoundTag tag = new CompoundTag();
        MarketCodec.write(market, tag);
        market.reset();
        MarketCodec.read(market, tag);
        assertEquals(history, market.getHistory());

        GlobalMarket.SeriesSnapshot woodSeries = market.historyOf("wood");
        assertEquals(GlobalMarket.MAX_SAMPLES, woodSeries.ticks().length);
        assertEquals(GlobalMarket.SAMPLE_INTERVAL_TICKS * 200, woodSeries.ticks()[woodSeries.ticks().length - 1]);
        assertEquals(market.getPrice("wood"), woodSeries.prices()[0], 1e-6f);

        GlobalMarket.SeriesSnapshot latest = market.latestHistoryOf("wood");
        assertEquals(1, latest.ticks().length);
        assertEquals(GlobalMarket.SAMPLE_INTERVAL_TICKS * 200, latest.ticks()[0]);
        assertEquals(0, market.historyOf("not_a_resource").ticks().length);
    }

    @Test
    void onlyListedResourcesAreOnTheMarket() {
        assertTrue(market.isListed("wood"));
        assertFalse(market.isListed("minecraft:stick"));
        market.setPrice("minecraft:stick", 1f);
        assertFalse(market.isListed("minecraft:stick"), "a stored price does not list an item");
    }
}
