package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.town.Town;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Builds typed events at stage changes. Formatting lives here so game systems
 * only name what completed.
 */
public final class ProductionEvents {
    private ProductionEvents() {
    }

    public static void townCreated(Town town) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> event(town, ProductionEvent.TOWN_CREATED, town.getId().toString(),
                (double) town.getPopulation(),
                Detail.of(Map.of(
                        "x", Integer.toString(town.getPosition().getX()),
                        "y", Integer.toString(town.getPosition().getY()),
                        "z", Integer.toString(town.getPosition().getZ()),
                        "biome", town.getBiome() == null ? "" : town.getBiome())),
                stock(town, null)));
    }

    public static void population(Town town, long from, long to) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> event(town, ProductionEvent.POPULATION_CHANGED, "pop", (double) to,
                Detail.of(Map.of("from", Long.toString(from), "to", Long.toString(to))),
                "pop=" + to));
    }

    public static void border(Town town, int from, int to) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> event(town, ProductionEvent.BORDER_CHANGED, "border", (double) to,
                Detail.of(Map.of("from", Integer.toString(from), "to", Integer.toString(to))),
                "border=" + to));
    }

    public static void workUnits(Town town, long from, long to) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> event(town, ProductionEvent.WORK_UNITS_CHANGED, "wu", (double) to,
                Detail.of(Map.of("from", Long.toString(from), "to", Long.toString(to))),
                "wu=" + to));
    }

    public static void recipeCompleted(Town town, String recipeId, long outputUnits,
            Map<String, Long> inputs, Map<String, Long> outputs) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> {
            Map<String, String> details = new LinkedHashMap<>();
            details.put("inputs", Detail.amounts(inputs));
            details.put("outputs", Detail.amounts(outputs));
            return event(town, ProductionEvent.RECIPE_COMPLETED, recipeId, (double) outputUnits,
                    Detail.of(details), stock(town, union(inputs, outputs)));
        });
    }

    public static void recipeStall(Town town, String recipeId, String previous, String reason) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        boolean resumed = reason == null;
        ProductionEventBus.post(() -> event(town,
                resumed ? ProductionEvent.RECIPE_RESUMED : ProductionEvent.RECIPE_STALLED,
                recipeId,
                null,
                Detail.of(Map.of(
                        "previous", previous == null ? "" : previous,
                        "reason", reason == null ? "" : reason)),
                ""));
    }

    /** Why each town chose its pending purchase, read before the cost was paid. */
    private static final Map<java.util.UUID, Map<String, String>> CHOSEN = new java.util.concurrent.ConcurrentHashMap<>();

    public static void researchChosen(Town town, String nodeId) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        Map<String, String> reason = new LinkedHashMap<>(ResearchReason.describe(town, nodeId));
        reason.put("node", nodeId);
        CHOSEN.put(town.getId(), reason);
    }

    public static void researchStarted(Town town, String nodeId, int level, Map<String, Long> cost) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        Map<String, String> chosen = CHOSEN.remove(town.getId());
        Map<String, String> reason;
        if (chosen != null && nodeId.equals(chosen.remove("node"))) {
            reason = chosen;
        } else {
            reason = ResearchReason.describe(town, nodeId);
        }
        ProductionEventBus.post(() -> {
            Map<String, String> details = new LinkedHashMap<>();
            details.put("cost", Detail.amounts(cost));
            details.put("level", Integer.toString(level));
            details.putAll(reason);
            return event(town, ProductionEvent.RESEARCH_STARTED, nodeId, (double) level,
                    Detail.of(details), stock(town, cost == null ? Set.of() : cost.keySet()));
        });
    }

    public static void researchCompleted(Town town, String nodeId, int level) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> event(town, ProductionEvent.RESEARCH_COMPLETED, nodeId, (double) level,
                Detail.of(Map.of("level", Integer.toString(level))), ""));
    }

    public static void upgradeLevel(Town town, String nodeId, int level) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> event(town, ProductionEvent.UPGRADE_LEVEL_GAINED, nodeId, (double) level,
                Detail.of(Map.of("level", Integer.toString(level))), ""));
    }

    public static void contract(Town town, String townName, String townId, String type, String contractId,
            String resource, long quantity, double pricePerUnit, String counterpartId, String counterpartName) {
        if (!ProductionEventBus.listening()) {
            return;
        }
        String name = town != null ? town.getName() : townName;
        String id = town != null ? town.getId().toString() : (townId == null ? "" : townId);
        ProductionEventBus.post(() -> {
            double total = pricePerUnit * quantity;
            Map<String, String> details = new LinkedHashMap<>();
            details.put("counterpart", counterpartName == null ? "" : counterpartName);
            details.put("counterpart_id", counterpartId == null ? "" : counterpartId);
            details.put("price_per_unit", Detail.number(pricePerUnit));
            details.put("price_total", Detail.number(total));
            details.put("quantity", Long.toString(quantity));
            details.put("resource", resource == null ? "" : resource);
            String stock = town == null || resource == null || resource.isEmpty()
                    ? ""
                    : stock(town, Set.of(resource));
            return new ProductionEvent(ProductionEventContext.gameTick(),
                    name == null ? "" : name, id, type,
                    contractId == null ? "" : contractId,
                    (double) quantity, Detail.of(details), stock);
        });
    }

    /**
     * The whole state of one town: every resource with its cap and escrow, population, work units,
     * happiness, border, research, upgrade levels and the food ceiling. The report's time series and
     * hard checks are built from these rows.
     */
    public static void snapshot(Town town) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> event(town, ProductionEvent.STATE_SNAPSHOT, town.getId().toString(),
                (double) town.getPopulation(), Detail.of(snapshotDetails(town)), stock(town, null)));
    }

    static Map<String, String> snapshotDetails(Town town) {
        Map<String, String> details = new LinkedHashMap<>();
        details.put("border", Integer.toString(town.getBoundaryRadius()));
        details.put("kit", town.getBiomeVariant() == null ? "" : town.getBiomeVariant());
        details.put("biome", town.getBiome() == null ? "" : town.getBiome());
        details.put("pop", Long.toString(town.getPopulation()));
        details.put("pop_cap", Detail.number(town.getStorageCap("pop")));
        details.put("wu", Long.toString(town.getWorkUnits()));
        details.put("wu_cap", Long.toString(town.getWorkUnitCap()));
        details.put("wage", Detail.number(Math.round(town.getProduction().getShadowWage() * 1000.0) / 1000.0));
        details.put("happiness", Detail.number(Math.round(town.getHappiness() * 10.0) / 10.0));
        details.put("tourists", Long.toString(town.getTouristCount() + town.getPendingTouristSpawns()));
        details.put("tourist_cap", Long.toString(town.getMaxTourists()));
        details.put("research", town.getUpgrades().getCurrentResearchNode() == null
                ? "" : town.getUpgrades().getCurrentResearchNode());
        details.put("border_can_grow", town.getUpgrades().canGrowBorderBy(1f) ? "yes" : "no");
        StringBuilder caps = new StringBuilder();
        StringBuilder escrow = new StringBuilder();
        StringBuilder buyAt = new StringBuilder();
        StringBuilder sellAt = new StringBuilder();
        StringBuilder usePerHour = new StringBuilder();
        StringBuilder prices = new StringBuilder();
        for (com.quackers29.businesscraft.economy.ResourceType type : ResourceRegistry.getAll()) {
            String id = type.getId();
            if (caps.length() > 0) {
                caps.append(',');
                buyAt.append(',');
                sellAt.append(',');
                prices.append(',');
            }
            prices.append(id).append(':').append(Detail.number(significant(
                    com.quackers29.businesscraft.economy.TownMarket.unitPrice(town, id), 4)));
            caps.append(id).append(':').append(Detail.number(Math.round(town.getStorageCap(id))));
            double[] targets = town.getReserves().targets(id);
            buyAt.append(id).append(':').append(Detail.number(Math.round(targets[0])));
            sellAt.append(id).append(':').append(Detail.number(Math.round(targets[1])));
            double use = town.getReserves().usePerHour(id);
            if (use > 0) {
                if (usePerHour.length() > 0) {
                    usePerHour.append(',');
                }
                usePerHour.append(id).append(':').append(Detail.number(Math.round(use * 1000.0) / 1000.0));
            }
            long held = town.getEscrowResourceCount(id);
            if (held != 0) {
                if (escrow.length() > 0) {
                    escrow.append(',');
                }
                escrow.append(id).append(':').append(held);
            }
        }
        details.put("caps", caps.toString());
        details.put("escrow", escrow.toString());
        details.put("buy_at", buyAt.toString());
        details.put("sell_at", sellAt.toString());
        details.put("use_h", usePerHour.toString());
        details.put("prices", prices.toString());
        TreeMap<String, Integer> levels = new TreeMap<>(town.getUpgrades().getUpgradeLevels());
        StringBuilder packed = new StringBuilder();
        for (Map.Entry<String, Integer> entry : levels.entrySet()) {
            if (packed.length() > 0) {
                packed.append(',');
            }
            packed.append(entry.getKey()).append(':').append(entry.getValue());
        }
        details.put("levels", packed.toString());
        details.put("food_ceiling", foodCeiling(town));
        return details;
    }

    /** {@code value} rounded to {@code digits} significant digits. */
    static double significant(double value, int digits) {
        if (value == 0 || !Double.isFinite(value)) {
            return value;
        }
        java.math.BigDecimal rounded = new java.math.BigDecimal(value)
                .round(new java.math.MathContext(digits, java.math.RoundingMode.HALF_EVEN));
        return rounded.doubleValue();
    }

    /**
     * Population the town's food output can feed: population times production capacity (every farm at
     * {@code max_batches}) over consumption rate, both per minute. Empty when nothing eats.
     */
    static String foodCeiling(Town town) {
        float produced = town.getProduction().getProductionCapacity("food");
        float consumed = town.getConsumptionRate("food");
        long pop = town.getPopulation();
        if (consumed <= 0f || pop <= 0) {
            return "";
        }
        return Detail.number(Math.round(pop * (double) produced / consumed));
    }

    /**
     * A simulated player traded with a town. {@code delta} is the town's change per resource (goods in
     * positive, money paid out negative), so the report's stock ledger can follow it.
     */
    public static void playerTrade(Town town, String resource, Map<String, Long> delta) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> event(town, ProductionEvent.PLAYER_TRADE, resource, null,
                Detail.of(Map.of("delta", Detail.amounts(delta))), stock(town, delta.keySet())));
    }

    /** A town stopped listing a resource after {@code unsold} auctions in a row found no buyer. */
    public static void relistPaused(Town town, String resource, int unsold) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> event(town, ProductionEvent.RELIST_PAUSED, resource, null,
                Detail.of(Map.of("unsold", Integer.toString(unsold))), ""));
    }

    /**
     * A town priced against its limit: {@code kind} "ask" (asking {@code price} per unit, {@code limit} its
     * selling floor) or "bid" (bid {@code price} for the lot, {@code limit} the most it would pay), with its own
     * cost of making the same amount ({@code own}, "none" when it cannot) and the limit's reason.
     */
    public static void priceLimit(Town town, String kind, String contractId, String resource, double price,
            double limit, double ownCost, String reason) {
        if (town == null || !ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> event(town, ProductionEvent.PRICE_LIMIT, resource, price,
                Detail.of(Map.of("kind", kind, "contract", contractId == null ? "" : contractId,
                        "limit", Double.isInfinite(limit) ? "inf" : Detail.number(limit),
                        "own", Double.isNaN(ownCost) ? "none" : Detail.number(ownCost),
                        "reason", reason == null ? "" : reason)), ""));
    }

    /** One row describing the run (time scale, layout); no town. */
    public static void runInfo(Map<String, String> details) {
        if (!ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> new ProductionEvent(ProductionEventContext.gameTick(), "", "",
                ProductionEvent.RUN_INFO, "run", null, Detail.of(details), ""));
    }

    /** Global market price of every resource; no town. */
    public static void market() {
        if (!ProductionEventBus.listening()) {
            return;
        }
        ProductionEventBus.post(() -> {
            Map<String, String> prices = new LinkedHashMap<>();
            for (com.quackers29.businesscraft.economy.ResourceType type : ResourceRegistry.getAll()) {
                prices.put(type.getId(), Detail.number(Math.round(
                        com.quackers29.businesscraft.economy.GlobalMarket.get().getPrice(type.getId()) * 1000.0) / 1000.0));
            }
            return new ProductionEvent(ProductionEventContext.gameTick(), "", "",
                    ProductionEvent.MARKET_SNAPSHOT, "market", null, Detail.of(prices), "");
        });
    }

    private static ProductionEvent event(Town town, String type, String subject, Double amount,
            String details, String stock) {
        return new ProductionEvent(ProductionEventContext.gameTick(),
                town.getName(), town.getId().toString(), type,
                subject == null ? "" : subject, amount, details, stock);
    }

    public static void touristArrival(Town town, java.util.UUID origin, int riders, double distance, int fare,
            long credited) {
        ProductionEventBus.post(() -> event(town, ProductionEvent.TOURIST_ARRIVAL, origin.toString(), (double) riders,
                Detail.of(Map.of("distance", Detail.number(distance), "credit", Long.toString(credited),
                        "fare", Integer.toString(fare))),
                stock(town, Set.of("money"))));
    }

    private static Set<String> union(Map<String, Long> inputs, Map<String, Long> outputs) {
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        if (inputs != null) {
            ids.addAll(inputs.keySet());
        }
        if (outputs != null) {
            ids.addAll(outputs.keySet());
        }
        return ids;
    }

    static String stock(Town town, Set<String> resourceIds) {
        TreeMap<String, Long> amounts = new TreeMap<>();
        if (resourceIds == null) {
            amounts.put("border", (long) town.getBoundaryRadius());
            amounts.put("pop", town.getPopulation());
            amounts.put("wu", town.getWorkUnits());
            for (Map.Entry<String, Long> entry : town.getAllResources().entrySet()) {
                if (ResourceRegistry.get(entry.getKey()) != null) {
                    amounts.put(entry.getKey(), entry.getValue());
                }
            }
        } else {
            for (String resourceId : resourceIds) {
                amounts.put(resourceId, count(town, resourceId));
            }
        }
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Long> entry : amounts.entrySet()) {
            if (out.length() > 0) {
                out.append(';');
            }
            out.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return out.toString();
    }

    private static long count(Town town, String resourceId) {
        if ("pop".equals(resourceId)) {
            return town.getPopulation();
        }
        if ("wu".equals(resourceId)) {
            return town.getWorkUnits();
        }
        if ("border".equals(resourceId)) {
            return town.getBoundaryRadius();
        }
        if ("tourist".equals(resourceId)) {
            return town.getTouristCount() + town.getPendingTouristSpawns();
        }
        return ResourceRegistry.get(resourceId) == null ? 0L : town.getResourceCount(resourceId);
    }
}
