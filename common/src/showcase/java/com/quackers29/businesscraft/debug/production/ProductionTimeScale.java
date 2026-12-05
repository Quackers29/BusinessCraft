package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.ResearchConfig;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Runs the economy {@code T} times faster without changing how its parts relate. Production and research
 * pace are multiplied by {@code T}; every contract timer and the research AI's daily window
 * ({@code production.dailyTickInterval}) are divided by {@code T}. Raising only the two pace dials (what the
 * old production showcase did) leaves auctions and deliveries on real minutes, so towns finish {@code T}
 * times more production cycles per auction than in a default world.
 *
 * <p>Not scaled, because they are fixed in code rather than config: how often a town checks for contracts
 * to list or bid on (every 500 ticks) and how often market prices decay (every 100 ticks). A {@code T = 1}
 * run is the reference that shows whether that matters.
 */
public final class ProductionTimeScale {
    private ProductionTimeScale() {
    }

    /** The timing settings this class scales, as loaded. */
    public record Settings(double productionSpeed, double researchSpeed, int dailyTickInterval,
            double auctionMinutes, double courierAcceptanceMinutes, double courierDeliveryMinutesPerMeter,
            double snailMailMinutesPerMeter) {

        public static Settings current() {
            return new Settings(ProductionConfig.get().speedMultiplier, ResearchConfig.get().speedMultiplier,
                    ProductionConfig.get().dailyTickInterval, ContractConfig.get().auctionDurationMinutes,
                    ContractConfig.get().courierAcceptanceMinutes,
                    ContractConfig.get().courierDeliveryMinutesPerMeter,
                    ContractConfig.get().snailMailDeliveryMinutesPerMeter);
        }

        public void install() {
            ProductionConfig.get().speedMultiplier = productionSpeed;
            ResearchConfig.get().speedMultiplier = researchSpeed;
            ProductionConfig.get().dailyTickInterval = dailyTickInterval;
            ContractConfig.get().auctionDurationMinutes = auctionMinutes;
            ContractConfig.get().courierAcceptanceMinutes = courierAcceptanceMinutes;
            ContractConfig.get().courierDeliveryMinutesPerMeter = courierDeliveryMinutesPerMeter;
            ContractConfig.get().snailMailDeliveryMinutesPerMeter = snailMailMinutesPerMeter;
        }

        /** {@code section.key=value} pairs, for the run_info row. */
        public Map<String, String> describe() {
            Map<String, String> out = new LinkedHashMap<>();
            out.put("production.speedMultiplier", Detail.number(productionSpeed));
            out.put("research.speedMultiplier", Detail.number(researchSpeed));
            out.put("production.dailyTickInterval", Integer.toString(dailyTickInterval));
            out.put("contracts.auctionDurationMinutes", Detail.number(auctionMinutes));
            out.put("contracts.courierAcceptanceMinutes", Detail.number(courierAcceptanceMinutes));
            out.put("contracts.courierDeliveryMinutesPerMeter", Detail.number(courierDeliveryMinutesPerMeter));
            out.put("contracts.snailMailDeliveryMinutesPerMeter", Detail.number(snailMailMinutesPerMeter));
            return out;
        }
    }

    /** {@code base} run {@code timeScale} times faster. */
    public static Settings scaled(Settings base, double timeScale) {
        if (!(timeScale > 0) || Double.isInfinite(timeScale)) {
            throw new IllegalArgumentException("time scale must be a positive number: " + timeScale);
        }
        return new Settings(base.productionSpeed() * timeScale, base.researchSpeed() * timeScale,
                (int) Math.max(1L, Math.round(base.dailyTickInterval() / timeScale)),
                base.auctionMinutes() / timeScale, base.courierAcceptanceMinutes() / timeScale,
                base.courierDeliveryMinutesPerMeter() / timeScale, base.snailMailMinutesPerMeter() / timeScale);
    }

    /** Scales the loaded settings and installs them. Returns what was there, to restore later. */
    public static Settings apply(double timeScale) {
        Settings before = Settings.current();
        scaled(before, timeScale).install();
        return before;
    }
}
