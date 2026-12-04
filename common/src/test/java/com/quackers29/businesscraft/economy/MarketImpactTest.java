package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.data.codec.MarketCodec;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Player trades move the global price index, which then drifts back. */
class MarketImpactTest {
    private final GlobalMarket market = GlobalMarket.get();

    @BeforeEach
    void setUp() {
        market.reset();
        market.setPrice("wood", 1f);
    }

    @AfterEach
    void tearDown() {
        market.reset();
    }

    @Test
    void aSaleNudgesThePriceDownInProportionToQuantity() {
        market.recordPlayerSale("wood", 64);
        float afterOne = market.getPrice("wood");
        assertEquals(Math.exp(-0.064), afterOne, 1e-5);

        market.recordPlayerSale("wood", 64);
        assertTrue(market.getPrice("wood") < afterOne);
        assertEquals(1f, market.getBasePrice("wood"), "the town-driven price is untouched");
    }

    @Test
    void aPurchaseNudgesThePriceUpAndCancelsAnEqualSale() {
        market.recordPlayerPurchase("wood", 64);
        assertEquals(Math.exp(0.064), market.getPrice("wood"), 1e-5);

        market.recordPlayerSale("wood", 64);
        assertEquals(1f, market.getPrice("wood"), 1e-5);
    }

    @Test
    void playersAloneCanAtMostHalveOrDoubleAPrice() {
        market.recordPlayerSale("wood", 1_000_000);
        assertEquals(0.5f, market.getPrice("wood"), 1e-5);
        market.recordPlayerPurchase("wood", 2_000_000);
        assertEquals(2f, market.getPrice("wood"), 1e-5);
    }

    @Test
    void theEffectHalvesEachDayAndFadesOut() {
        market.advanceTo(0);
        market.recordPlayerSale("wood", 400);

        market.advanceTo(MarketImpact.HALF_LIFE_TICKS);
        assertEquals(-0.2, market.getPlayerOffset("wood"), 1e-9);

        market.advanceTo(MarketImpact.HALF_LIFE_TICKS * 30);
        assertEquals(0.0, market.getPlayerOffset("wood"));
        assertEquals(1f, market.getPrice("wood"));
    }

    @Test
    void contractTradesLearnWithoutBakingInThePlayerEffect() {
        market.recordPlayerSale("wood", 500);
        market.recordTrade("wood", 1, 1f);
        assertEquals(1f, market.getBasePrice("wood"), 1e-5);
    }

    @Test
    void offsetsSurviveASaveAndKeepFading() {
        market.advanceTo(0);
        market.recordPlayerSale("wood", 400);
        CompoundTag tag = new CompoundTag();
        MarketCodec.write(market, tag);
        market.reset();

        MarketCodec.read(market, tag);

        assertEquals(-0.4, market.getPlayerOffset("wood"), 1e-9);
        market.advanceTo(MarketImpact.HALF_LIFE_TICKS);
        assertEquals(-0.2, market.getPlayerOffset("wood"), 1e-9);
    }
}
