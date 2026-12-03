package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.town.Town;

import java.util.UUID;

/**
 * The small bonus a destination town gets for itself when tourists arrive. It is extra: the fare on
 * the payment board is not reduced.
 */
final class ArrivalReward {
    private static final String TREASURY_RESOURCE = "money";

    private ArrivalReward() {
    }

    /**
     * @param destination  the town the tourists arrived at
     * @param originTownId the town they came from
     * @param fare         emeralds the batch paid; an arrival that paid nothing earns no bonus
     */
    static void grant(Town destination, UUID originTownId, int fare) {
        int size = TouristConfig.get().arrivalRewardSize;
        if (size <= 0 || fare <= 0 || destination.getId().equals(originTownId)) {
            return;
        }
        switch (TouristConfig.get().arrivalReward) {
            case TREASURY -> payTreasury(destination, fare * (size / 100.0));
            case HAPPINESS -> destination.cheerVisitors(size);
            case NONE -> {
            }
        }
    }

    /** Fractions of an emerald carry over to later arrivals; a full treasury takes nothing. */
    private static void payTreasury(Town town, double emeralds) {
        if (ResourceRegistry.get(TREASURY_RESOURCE) == null) {
            return;
        }
        double room = Math.floor((double) town.getStockService().getStorageCap(TREASURY_RESOURCE)
                - town.getTotalResourceCount(TREASURY_RESOURCE)
                - town.getInTransitResourceCount(TREASURY_RESOURCE));
        if (room > 0) {
            town.depositUnits(TREASURY_RESOURCE, Math.min(emeralds, room));
        }
    }
}
