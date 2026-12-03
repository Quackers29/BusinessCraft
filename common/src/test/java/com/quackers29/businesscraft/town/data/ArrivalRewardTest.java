package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.ConfigReader;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.data.codec.TownCodec;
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
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** G3: a destination town gets a small bonus of its own when paying tourists arrive. */
class ArrivalRewardTest {
    private static final BlockPos ORIGIN_POS = new BlockPos(2000, 64, 0);

    @TempDir
    Path dir;

    private ProductionTestEnv env;
    private TouristConfig savedTourists;
    private EconomyConfig savedEconomy;
    private Town town;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(dir);
        env.loadBundledRegistries();
        savedTourists = TouristConfig.get();
        savedEconomy = EconomyConfig.get();
        TouristConfig.use(new TouristConfig());
        EconomyConfig.use(new EconomyConfig());
        town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Destination");
        town.getUpgrades().accumulateFlatModifier("storage_cap_all", 1000);
    }

    @AfterEach
    void tearDown() {
        TouristConfig.use(savedTourists);
        EconomyConfig.use(savedEconomy);
        env.close();
    }

    /** One tourist from {@code origin} over {@code distance} blocks, paid out at once. */
    private void arrive(UUID origin, double distance) {
        VisitBuffer buffer = new VisitBuffer();
        buffer.addVisitor(origin, ORIGIN_POS);
        buffer.updateVisitorDistance(origin, distance);
        new VisitorProcessingHelper().flushVisitBuffer(buffer, town, null, town.getPosition());
    }

    private long treasury() {
        return town.getResourceCount("money");
    }

    @Test
    void treasuryIsTheDefaultAndTakesAShareOfTheFare() {
        arrive(UUID.randomUUID(), 2000); // fare 20, 10 percent

        assertEquals(2, treasury());
        assertEquals(0, town.getVisitorCheer());
    }

    @Test
    void treasuryCarriesFractionsBetweenArrivals() {
        arrive(UUID.randomUUID(), 500); // fare 5, bonus 0.5
        assertEquals(0, treasury());

        arrive(UUID.randomUUID(), 500);
        assertEquals(1, treasury());
    }

    @Test
    void treasuryStopsAtTheStorageCap() {
        long cap = (long) town.getStockService().getStorageCap("money");
        town.addResource("money", cap - 1);

        arrive(UUID.randomUUID(), 2000);

        assertEquals(cap, treasury());
    }

    @Test
    void happinessBoostDoesNotStackAndFades() {
        TouristConfig.get().arrivalReward = ArrivalRewardMode.HAPPINESS;
        town.setHappiness(20);
        float before = town.getHappiness();

        arrive(UUID.randomUUID(), 2000);
        arrive(UUID.randomUUID(), 2000);

        assertEquals(before + 10, town.getHappiness(), 0.001f);
        assertEquals(0, treasury());
        for (int i = 0; i < 2400; i++) {
            town.tick();
        }
        assertEquals(9, town.getVisitorCheer(), 0.05f);
    }

    @Test
    void happinessBoostSurvivesSaving() {
        town.cheerVisitors(7);

        assertEquals(7, TownCodec.read(TownCodec.write(town)).getVisitorCheer(), 0.001f);
    }

    @Test
    void noneAndZeroSizeGiveNothing() {
        TouristConfig.get().arrivalReward = ArrivalRewardMode.NONE;
        arrive(UUID.randomUUID(), 2000);
        for (ArrivalRewardMode mode : ArrivalRewardMode.values()) {
            TouristConfig.get().arrivalReward = mode;
            TouristConfig.get().arrivalRewardSize = 0;
            arrive(UUID.randomUUID(), 2000);
        }

        assertEquals(0, treasury());
        assertEquals(0, town.getVisitorCheer());
    }

    @Test
    void sameTownAndUnpaidArrivalsGiveNothing() {
        for (ArrivalRewardMode mode : ArrivalRewardMode.values()) {
            TouristConfig.get().arrivalReward = mode;
            arrive(town.getId(), 2000);
            arrive(UUID.randomUUID(), 50); // below minPayoutDistance
            arrive(UUID.randomUUID(), 0); // no distance recorded
        }

        assertEquals(0, treasury());
        assertEquals(0, town.getVisitorCheer());
    }

    @Test
    void configReadsModeAndLimitsSize() {
        TouristConfig config = new TouristConfig();
        Map<String, Object> values = Map.of("tourists.arrivalReward", "Happiness", "tourists.arrivalRewardSize", 500);
        config.read(new ConfigReader(values::get));
        assertEquals(ArrivalRewardMode.HAPPINESS, config.arrivalReward);
        assertEquals(100, config.arrivalRewardSize);

        ConfigReader bad = new ConfigReader(Map.<String, Object>of("tourists.arrivalReward", "gold")::get);
        TouristConfig fallback = new TouristConfig();
        fallback.read(bad);
        assertEquals(ArrivalRewardMode.TREASURY, fallback.arrivalReward);
        assertEquals(1, bad.problems().size());
    }
}
