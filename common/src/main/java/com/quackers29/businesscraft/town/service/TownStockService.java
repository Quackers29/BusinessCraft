package com.quackers29.businesscraft.town.service;

import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.town.Town;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A town's stock, storage caps and the boundary between physical items and the ledger.
 * <p>
 * Stock, escrow and wants are keyed by logical resource id (items.csv {@code item_id}). An item no
 * resource covers is keyed by its registry name and counts as one unit. Items are converted only
 * where they physically enter or leave a town.
 * <p>
 * Storage caps limit what a town gains on its own (production, auction purchases). Goods already
 * paid for, refunds and player deposits are never discarded for lack of room.
 */
public class TownStockService {
    private static final float WHOLE_UNIT_EPSILON = 1.0e-4f;

    private final Town town;

    public TownStockService(Town town) {
        this.town = town;
    }

    // ===== Item boundary =====

    /** The ledger id an item is stored under, or null for no item. */
    public static String idFor(ResourceId itemId) {
        if (itemId == null || ResourceId.AIR.equals(itemId)) {
            return null;
        }
        ResourceType type = ResourceRegistry.getFor(itemId);
        return type != null ? type.getId() : itemId.toString();
    }

    /** Ledger units one of this item is worth. */
    public static float unitValue(ResourceId itemId) {
        ResourceType type = ResourceRegistry.getFor(itemId);
        return type == null ? 1.0f : type.getUnitValue(itemId);
    }

    /** The registered item a ledger id is handed out or displayed as, or null if there is none. */
    public static ResourceId itemIdFor(String resourceId) {
        if (resourceId == null) {
            return null;
        }
        ResourceType type = ResourceRegistry.get(resourceId);
        // Unregistered items are keyed by their namespaced registry name
        ResourceId itemId = type != null ? type.getCanonicalItemId()
                : resourceId.indexOf(':') >= 0 ? ResourceId.tryParse(resourceId) : null;
        return McIds.exists(itemId) ? itemId : null;
    }

    /** The ledger id of the emeralds contracts are paid in. */
    public static String emeraldId() {
        return idFor(ResourceId.EMERALD);
    }

    /** Ledger amounts keyed by display item, for clients that draw icons. */
    public static Map<ResourceId, Long> itemView(Map<String, Long> amounts) {
        Map<ResourceId, Long> view = new LinkedHashMap<>();
        amounts.forEach((resourceId, amount) -> {
            ResourceId itemId = itemIdFor(resourceId);
            if (itemId != null) {
                view.merge(itemId, amount, Long::sum);
            }
        });
        return view;
    }

    /**
     * Takes physical items into stock at their unit value. Fractions of a unit are carried until
     * they add up to a whole one.
     */
    public void depositItem(ResourceId itemId, long count) {
        String resourceId = idFor(itemId);
        if (resourceId == null || count <= 0) {
            return;
        }
        town.depositUnits(resourceId, (double) unitValue(itemId) * count);
    }

    // ===== Stock and caps =====

    /** Spendable amount of a resource or town statistic. */
    public float getStock(String resourceId) {
        return switch (resourceId) {
            case "pop" -> town.getPopulation();
            case "happiness" -> town.getHappiness();
            case "wu" -> town.getWorkUnits();
            // Current tourists, active and waiting to spawn
            case "tourist" -> town.getTouristCount() + town.getPendingTouristSpawns();
            // Cumulative arrivals and distance, used as requirements
            case "tourism" -> town.getTotalTouristsArrived();
            case "tourism_dist" -> (float) town.getTotalTouristDistance();
            default -> town.getResourceCount(resourceId);
        };
    }

    public float getStorageCap(String resourceId) {
        switch (resourceId) {
            case "pop":
                return town.getUpgrades().getModifier("pop_cap");
            case "tourist":
                return town.getUpgrades().getModifier("tourist_cap");
            case "wu":
                return town.getWorkUnitCap();
            case "tourism":
            case "tourism_dist":
                return Float.MAX_VALUE;
            default:
                return town.getUpgrades().getModifier("storage_cap_all")
                        + town.getUpgrades().getModifier("storage_cap_" + resourceId);
        }
    }

    /**
     * Whether {@code incoming} more units of a stored resource stay within its cap, counting what
     * is held, locked in auctions and already on its way.
     */
    public boolean fits(String resourceId, double incoming, long inTransit) {
        return (double) town.getTotalResourceCount(resourceId) + inTransit + incoming <= getStorageCap(resourceId);
    }

    /**
     * Pays one cost line, rounding a fraction up to a whole unit. Statistics such as population,
     * tourists and tourism totals are requirements and are never spent.
     *
     * @return the units taken
     */
    public long payCost(String resourceId, float amount) {
        long units = (long) Math.ceil(amount - WHOLE_UNIT_EPSILON);
        if (units <= 0) {
            return 0;
        }
        switch (resourceId) {
            case "pop", "happiness", "tourist", "tourism", "tourism_dist":
                return 0;
            case "wu":
                town.addWorkUnits(-units);
                return units;
            default:
                town.addResource(resourceId, -units);
                return units;
        }
    }
}
