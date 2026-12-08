package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.service.TownStockService;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Every graphable town metric: the fixed stats, stock of every resource, and market prices.
 * Adding a stat is one entry in {@link #STATS}.
 */
public final class TownGraphMetrics {
    public static final String STAT_PREFIX = "stat:";
    public static final String STOCK_PREFIX = "stock:";
    public static final String PRICE_PREFIX = "price:";

    public static final String MONEY = STAT_PREFIX + "money";
    public static final String POPULATION = STAT_PREFIX + "population";
    public static final String TOURISTS = STAT_PREFIX + "tourists";
    public static final String ARRIVALS = STAT_PREFIX + "arrivals";
    public static final String HAPPINESS = STAT_PREFIX + "happiness";
    public static final String BORDER = STAT_PREFIX + "border";
    public static final String WORK_UNITS = STAT_PREFIX + "wu";
    public static final String RESEARCH_SPEED = STAT_PREFIX + "research_speed";

    /** A fixed stat: its id, name, icon, unit and how to read it. */
    private record Stat(String id, String name, String icon, String unit, ToDoubleFunction<Town> value) {
    }

    private static final List<Stat> STATS = List.of(
            new Stat(MONEY, "Town Treasury", null, null,
                    town -> Math.max(0L, town.getTotalResourceCount(Currency.ledgerId()))),
            new Stat(POPULATION, "Population", "minecraft:bell", "", Town::getPopulation),
            new Stat(TOURISTS, "Tourists", "minecraft:compass", "", Town::getTouristCount),
            new Stat(ARRIVALS, "Total Arrivals", "minecraft:minecart", "", Town::getTotalTouristsArrived),
            new Stat(HAPPINESS, "Happiness", "minecraft:sunflower", "%", Town::getHappiness),
            new Stat(BORDER, "Border Radius", "minecraft:oak_fence", "m", Town::getBoundaryRadius),
            new Stat(WORK_UNITS, "Work Units", "minecraft:iron_pickaxe", "WU", Town::getWorkUnits),
            new Stat(RESEARCH_SPEED, "Research Speed", "minecraft:book", "%",
                    town -> town.getUpgrades().getResearchSpeed() * 100.0));

    private TownGraphMetrics() {
    }

    /** Prices are only graphed while trading is on. */
    public static boolean pricesEnabled() {
        return EconomyConfig.get().tradingEnabled;
    }

    /** Prices keep positive values only; stats and stock keep zeros. */
    public static boolean allowsZero(String metricId) {
        return metricId == null || !metricId.startsWith(PRICE_PREFIX);
    }

    /** Ids of every fixed stat, in display order. */
    public static List<String> statIds() {
        return STATS.stream().map(Stat::id).toList();
    }

    /** Resource ids whose stock can be graphed: every resource except the currency. */
    public static List<String> stockResourceIds() {
        String currency = Currency.ledgerId();
        List<String> ids = new ArrayList<>();
        for (ResourceType type : ResourceRegistry.getAll()) {
            String id = type.getId();
            if (id != null && !id.isEmpty() && !id.equals(currency) && !id.equals(Currency.MONEY)) {
                ids.add(id);
            }
        }
        return ids;
    }

    /** Resource ids with a market price graph: listed resources except the currency, when trading is on. */
    public static List<String> priceResourceIds() {
        if (!pricesEnabled()) {
            return List.of();
        }
        GlobalMarket market = GlobalMarket.get();
        List<String> ids = new ArrayList<>();
        for (String id : stockResourceIds()) {
            if (market.isListed(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    /** The metric for {@code metricId}, or {@code null} if unknown or not available now. */
    public static GraphMetric find(String metricId) {
        if (metricId == null || metricId.isEmpty()) {
            return null;
        }
        for (Stat stat : STATS) {
            if (stat.id().equals(metricId)) {
                return statMetric(stat);
            }
        }
        if (metricId.startsWith(STOCK_PREFIX)) {
            String resourceId = metricId.substring(STOCK_PREFIX.length());
            return stockResourceIds().contains(resourceId) ? stockMetric(resourceId) : null;
        }
        if (metricId.startsWith(PRICE_PREFIX)) {
            String resourceId = metricId.substring(PRICE_PREFIX.length());
            return priceResourceIds().contains(resourceId) ? priceMetric(resourceId) : null;
        }
        return null;
    }

    /**
     * Everything the graph screen lists for {@code town}: all stats, stock of resources the town
     * holds or has history for, and prices when trading is on.
     */
    public static List<GraphMetric> catalog(Town town, GraphHistory history) {
        List<GraphMetric> out = new ArrayList<>();
        for (Stat stat : STATS) {
            out.add(statMetric(stat));
        }
        List<GraphMetric> stock = new ArrayList<>();
        for (String resourceId : stockResourceIds()) {
            String id = STOCK_PREFIX + resourceId;
            boolean held = town != null && town.getTotalResourceCount(resourceId) > 0L;
            boolean recorded = town != null && history != null && history.hasTownSeries(town.getId(), id);
            if (held || recorded) {
                stock.add(stockMetric(resourceId));
            }
        }
        stock.sort(Comparator.comparing(GraphMetric::displayName, String.CASE_INSENSITIVE_ORDER));
        out.addAll(stock);
        List<GraphMetric> prices = new ArrayList<>();
        for (String resourceId : priceResourceIds()) {
            prices.add(priceMetric(resourceId));
        }
        prices.sort(Comparator.comparing(GraphMetric::displayName, String.CASE_INSENSITIVE_ORDER));
        out.addAll(prices);
        return out;
    }

    /** {@code town}'s current value for {@code metricId}, or {@code NaN}. */
    public static float townValue(String metricId, Town town) {
        if (town == null || metricId == null) {
            return Float.NaN;
        }
        for (Stat stat : STATS) {
            if (stat.id().equals(metricId)) {
                return (float) stat.value().applyAsDouble(town);
            }
        }
        if (metricId.startsWith(STOCK_PREFIX)) {
            return (float) Math.max(0L, town.getTotalResourceCount(metricId.substring(STOCK_PREFIX.length())));
        }
        if (metricId.startsWith(PRICE_PREFIX)) {
            String resourceId = metricId.substring(PRICE_PREFIX.length());
            return GlobalMarket.get().isListed(resourceId) ? TownMarket.unitPrice(town, resourceId) : Float.NaN;
        }
        return Float.NaN;
    }

    /** The global value for {@code metricId} (prices only), or {@code NaN}. */
    public static float globalValue(String metricId) {
        if (metricId == null || !metricId.startsWith(PRICE_PREFIX)) {
            return Float.NaN;
        }
        String resourceId = metricId.substring(PRICE_PREFIX.length());
        GlobalMarket market = GlobalMarket.get();
        return market.isListed(resourceId) ? market.getPrice(resourceId) : Float.NaN;
    }

    /** Records every available metric of {@code towns} (and global prices) at {@code tick}. */
    public static void recordAll(GraphHistory history, long tick, Collection<Town> towns) {
        List<String> stockIds = stockResourceIds();
        List<String> priceIds = priceResourceIds();
        for (String resourceId : priceIds) {
            history.recordGlobal(PRICE_PREFIX + resourceId, tick, globalValue(PRICE_PREFIX + resourceId));
        }
        for (Town town : towns) {
            if (town == null || town.getId() == null) {
                continue;
            }
            for (Stat stat : STATS) {
                history.recordTown(town.getId(), stat.id(), tick, (float) stat.value().applyAsDouble(town));
            }
            for (String resourceId : stockIds) {
                String id = STOCK_PREFIX + resourceId;
                long count = town.getTotalResourceCount(resourceId);
                // A stock line starts the first time the town holds some, so empty lines aren't saved
                if (count > 0L || history.hasTownSeries(town.getId(), id)) {
                    history.recordTown(town.getId(), id, tick, (float) Math.max(0L, count));
                }
            }
            for (String resourceId : priceIds) {
                String id = PRICE_PREFIX + resourceId;
                history.recordTown(town.getId(), id, tick, townValue(id, town));
            }
        }
    }

    private static GraphMetric statMetric(Stat stat) {
        if (MONEY.equals(stat.id())) {
            ResourceId icon = Currency.itemId();
            return new GraphMetric(stat.id(), GraphCategory.STATS, stat.name(),
                    icon != null ? icon.toString() : "", Currency.name(), false, true);
        }
        return new GraphMetric(stat.id(), GraphCategory.STATS, stat.name(), stat.icon(), stat.unit(), false, true);
    }

    private static GraphMetric stockMetric(String resourceId) {
        return new GraphMetric(STOCK_PREFIX + resourceId, GraphCategory.STOCK, displayName(resourceId),
                iconFor(resourceId), "", false, true);
    }

    private static GraphMetric priceMetric(String resourceId) {
        return new GraphMetric(PRICE_PREFIX + resourceId, GraphCategory.PRICES, displayName(resourceId),
                iconFor(resourceId), Currency.name(), true, false);
    }

    private static String displayName(String resourceId) {
        ResourceType type = ResourceRegistry.get(resourceId);
        if (type != null && type.getDisplayName() != null && !type.getDisplayName().isBlank()) {
            return type.getDisplayName();
        }
        return resourceId;
    }

    private static String iconFor(String resourceId) {
        ResourceType type = ResourceRegistry.get(resourceId);
        ResourceId item = type != null && type.getCanonicalItemId() != null
                ? type.getCanonicalItemId()
                : TownStockService.itemIdFor(resourceId);
        return item != null ? item.toString() : "";
    }
}
