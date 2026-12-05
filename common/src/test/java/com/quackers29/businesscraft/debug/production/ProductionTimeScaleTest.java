package com.quackers29.businesscraft.debug.production;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductionTimeScaleTest {
    private static final ProductionTimeScale.Settings DEFAULTS =
            new ProductionTimeScale.Settings(1.0, 1.0, 24000, 1.0, 2.0, 0.05, 0.1);

    /** Production and research go T times faster; every timer is T times shorter, so ratios hold. */
    @Test
    void scalesPaceUpAndTimersDownByTheSameFactor() {
        ProductionTimeScale.Settings scaled = ProductionTimeScale.scaled(DEFAULTS, 20.0);
        assertEquals(20.0, scaled.productionSpeed());
        assertEquals(20.0, scaled.researchSpeed());
        assertEquals(1200, scaled.dailyTickInterval());
        assertEquals(0.05, scaled.auctionMinutes(), 1e-12);
        assertEquals(0.1, scaled.courierAcceptanceMinutes(), 1e-12);
        assertEquals(0.0025, scaled.courierDeliveryMinutesPerMeter(), 1e-12);
        assertEquals(0.005, scaled.snailMailMinutesPerMeter(), 1e-12);
        // Production cycles per auction stay what they are at default.
        assertEquals(DEFAULTS.productionSpeed() * DEFAULTS.auctionMinutes(),
                scaled.productionSpeed() * scaled.auctionMinutes(), 1e-12);
    }

    @Test
    void scaleOneChangesNothing() {
        assertEquals(DEFAULTS, ProductionTimeScale.scaled(DEFAULTS, 1.0));
    }

    @Test
    void applyInstallsAndReturnsWhatWasThere() {
        ProductionTimeScale.Settings before = ProductionTimeScale.Settings.current();
        try {
            DEFAULTS.install();
            ProductionTimeScale.Settings previous = ProductionTimeScale.apply(4.0);
            assertEquals(DEFAULTS, previous);
            assertEquals(ProductionTimeScale.scaled(DEFAULTS, 4.0), ProductionTimeScale.Settings.current());
        } finally {
            before.install();
        }
    }

    @Test
    void rejectsANonPositiveScale() {
        assertThrows(IllegalArgumentException.class, () -> ProductionTimeScale.scaled(DEFAULTS, 0.0));
        assertThrows(IllegalArgumentException.class, () -> ProductionTimeScale.scaled(DEFAULTS, Double.NaN));
    }
}
