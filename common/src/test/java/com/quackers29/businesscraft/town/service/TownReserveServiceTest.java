package com.quackers29.businesscraft.town.service;

import com.quackers29.businesscraft.config.EconomyConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reserve hours and the buy and sell targets built from them. */
class TownReserveServiceTest {
    private static EconomyConfig config() {
        EconomyConfig c = new EconomyConfig();
        c.reserveBuyHours = 48;
        c.reserveSellHours = 120;
        c.reserveFloorLow = 100;
        c.reserveFloorHigh = 300;
        c.reserveMaxCapPercent = 90;
        return c;
    }

    @Test
    void targetsFollowUse() {
        // 10 an hour: buy below 480, sell above 1200
        assertArrayEquals(new double[] {480, 1200}, TownReserveService.targets(10, 10_000, config()), 1e-9);
    }

    @Test
    void aResourceNobodyUsesFallsBackToTheFloors() {
        assertArrayEquals(new double[] {100, 300}, TownReserveService.targets(0, 10_000, config()), 1e-9);
    }

    @Test
    void targetsStayUnderTheCap() {
        // Sell target 1200 is held to 90% of a 1000 cap; buy target 480 fits
        assertArrayEquals(new double[] {480, 900}, TownReserveService.targets(10, 1000, config()), 1e-9);
        // Both would pass 90% of 400: buy target never above sell target
        assertArrayEquals(new double[] {360, 360}, TownReserveService.targets(10, 400, config()), 1e-9);
    }

    @Test
    void anUncappedResourceIsNotHeldDown() {
        assertArrayEquals(new double[] {480, 1200}, TownReserveService.targets(10, Float.MAX_VALUE, config()), 1e-9);
    }

    @Test
    void hoursAreStockOverUse() {
        assertEquals(24.0, TownReserveService.hours(240, 10), 1e-9);
        assertEquals(0.0, TownReserveService.hours(-5, 10), 1e-9);
        assertTrue(Double.isInfinite(TownReserveService.hours(5, 0)));
        assertEquals(0.0, TownReserveService.hours(0, 0), 1e-9);
    }
}
