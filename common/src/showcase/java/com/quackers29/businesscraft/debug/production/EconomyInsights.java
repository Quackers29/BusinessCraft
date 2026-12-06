package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.production.NeedsRegistry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The parts of the production report about the economy between towns (economy plan #127 step 6): what each
 * town's land makes cheap and whether it runs those recipes, what goods move between lands, how far prices
 * spread between towns, and which tier of each need towns live on. Each part adds metrics for the baselines,
 * and the plan's targets become warnings.
 */
final class EconomyInsights {
    /** Plan #127 targets. */
    static final int TARGET_GOODS_SOLD = 5;
    static final double TARGET_SOLD_SHARE = 0.35;
    static final double TARGET_WU_AT_CAP = 0.5;
    /** A recipe counts towards a town's labour costs once it made this many units there. */
    static final double MIN_UNITS = 20;
    /** Labour cost is compared between towns only for recipes this many towns ran. */
    static final int MIN_TOWNS = 3;
    private static final String CURRENCY = "money";

    private EconomyInsights() {
    }

    /** Units of goods (not emeralds, population or labour) in {@code outputs}. */
    static double goods(Map<String, Double> outputs) {
        double units = 0;
        for (Map.Entry<String, Double> e : outputs.entrySet()) {
            if (!CURRENCY.equals(e.getKey()) && ResourceRegistry.get(e.getKey()) != null) {
                units += e.getValue();
            }
        }
        return units;
    }

    /** Labour per unit by recipe, for one town: recipes that use labour and made at least {@link #MIN_UNITS}. */
    static Map<String, Double> labourPerUnit(ProductionReport.TownData town) {
        Map<String, Double> out = new TreeMap<>();
        town.recipeLabour.forEach((recipe, wuAndUnits) -> {
            if (wuAndUnits[0] > 0 && wuAndUnits[1] >= MIN_UNITS && !NeedsRegistry.isNeed(recipe)) {
                out.put(recipe, wuAndUnits[0] / wuAndUnits[1]);
            }
        });
        return out;
    }

    /**
     * One town's land advantage: the recipe whose labour cost is lowest against the mean of every town running
     * it, and how much of it the town made against the mean of those towns. A town with an edge should make
     * more of it than the others do.
     */
    record Edge(String town, String biome, String recipe, double ratio, double units, double meanUnits) {
        boolean runsIt() {
            return units > meanUnits;
        }

        double unitsRatio() {
            return meanUnits > 0 ? units / meanUnits : 0;
        }
    }

    static List<Edge> edges(ProductionReport.Model m) {
        Map<String, List<Double>> costs = new TreeMap<>();
        Map<String, List<Double>> units = new TreeMap<>();
        Map<String, Map<String, Double>> perTown = new LinkedHashMap<>();
        for (ProductionReport.TownData town : m.towns.values()) {
            Map<String, Double> own = labourPerUnit(town);
            perTown.put(town.id, own);
            own.forEach((recipe, cost) -> {
                costs.computeIfAbsent(recipe, r -> new ArrayList<>()).add(cost);
                units.computeIfAbsent(recipe, r -> new ArrayList<>()).add(town.recipeLabour.get(recipe)[1]);
            });
        }
        List<Edge> out = new ArrayList<>();
        for (ProductionReport.TownData town : m.towns.values()) {
            String best = null;
            double bestRatio = Double.POSITIVE_INFINITY;
            for (Map.Entry<String, Double> e : perTown.get(town.id).entrySet()) {
                List<Double> all = costs.get(e.getKey());
                if (all.size() < MIN_TOWNS) {
                    continue;
                }
                double mean = all.stream().mapToDouble(Double::doubleValue).average().orElse(0);
                double ratio = mean > 0 ? e.getValue() / mean : 1;
                if (ratio < bestRatio) {
                    bestRatio = ratio;
                    best = e.getKey();
                }
            }
            if (best == null) {
                continue;
            }
            double meanUnits = units.get(best).stream().mapToDouble(Double::doubleValue).average().orElse(0);
            out.add(new Edge(town.name, town.biome, best, bestRatio, town.recipeLabour.get(best)[1], meanUnits));
        }
        return out;
    }

    /** A sold auction: seller, buyer and price per unit. */
    record Sale(String resource, long quantity, String seller, String buyer, double perUnit) {
    }

    static List<Sale> sales(ProductionReport.Model m) {
        List<Sale> out = new ArrayList<>();
        for (ProductionReport.Auction a : m.auctions.values()) {
            if (!a.winner.isEmpty() && !Double.isNaN(a.winningBid)) {
                out.add(new Sale(a.resource, a.quantity, a.seller, a.winner, a.winningBid));
            }
        }
        return out;
    }

    private static Map<String, String> biomeByName(ProductionReport.Model m) {
        Map<String, String> out = new TreeMap<>();
        for (ProductionReport.TownData town : m.towns.values()) {
            out.put(town.name, town.biome.isEmpty() ? "?" : town.biome.replace("minecraft:", ""));
        }
        return out;
    }

    /** Price per unit across sales of one good: min, median, max. */
    record Spread(String resource, int sales, double min, double median, double max) {
        double ratio() {
            return min > 0 ? max / min : 0;
        }
    }

    static List<Spread> spreads(List<Sale> sales) {
        Map<String, List<Double>> prices = new TreeMap<>();
        for (Sale s : sales) {
            prices.computeIfAbsent(s.resource(), r -> new ArrayList<>()).add(s.perUnit());
        }
        List<Spread> out = new ArrayList<>();
        prices.forEach((resource, list) -> {
            list.sort(Double::compare);
            out.add(new Spread(resource, list.size(), list.get(0), list.get(list.size() / 2),
                    list.get(list.size() - 1)));
        });
        return out;
    }

    /** Cycles of each need by tier resource, over every town. */
    static Map<String, Map<String, Long>> needTiers(ProductionReport.Model m) {
        Map<String, Map<String, Long>> out = new TreeMap<>();
        for (ProductionReport.TownData town : m.towns.values()) {
            town.needTierCycles.forEach((need, tiers) -> tiers.forEach((resource, n) ->
                    out.computeIfAbsent(need, k -> new TreeMap<>()).merge(resource, n, Long::sum)));
        }
        return out;
    }

    static void metrics(ProductionReport.Model m, Map<String, Double> out) {
        List<Edge> edges = edges(m);
        if (!edges.isEmpty()) {
            out.put("land.specialised_share", round(edges.stream().filter(Edge::runsIt).count() / (double) edges.size()));
        }
        List<Sale> sales = sales(m);
        long crossLand = 0;
        Map<String, String> biome = biomeByName(m);
        for (Sale s : sales) {
            if (!biome.getOrDefault(s.seller(), "?").equals(biome.getOrDefault(s.buyer(), "?"))) {
                crossLand++;
            }
        }
        if (!sales.isEmpty()) {
            out.put("trade.cross_land_share", round(crossLand / (double) sales.size()));
        }
        for (Spread s : spreads(sales)) {
            if (s.sales() >= 3) {
                out.put("market." + s.resource() + ".price_spread", round(s.ratio()));
            }
        }
        double boughtShareSum = 0;
        int counted = 0;
        for (ProductionReport.TownData town : m.towns.values()) {
            double made = goods(town.produced);
            double bought = 0;
            for (Sale s : sales) {
                if (s.buyer().equals(town.name)) {
                    bought += s.quantity();
                }
            }
            if (made + bought > 0) {
                boughtShareSum += bought / (made + bought);
                counted++;
            }
        }
        if (counted > 0) {
            out.put("trade.bought_share_mean", round(boughtShareSum / counted));
        }
        double moneyShare = 0;
        int moneyTowns = 0;
        for (ProductionReport.TownData town : m.towns.values()) {
            double sum = 0;
            int n = 0;
            for (ProductionReport.Snap s : town.snaps) {
                double cap = s.caps().getOrDefault(CURRENCY, 0.0);
                if (cap > 0) {
                    sum += s.stock().getOrDefault(CURRENCY, 0.0) / cap;
                    n++;
                }
            }
            if (n > 0) {
                moneyShare += sum / n;
                moneyTowns++;
            }
        }
        if (moneyTowns > 0) {
            out.put("money.share_of_cap_mean", round(moneyShare / moneyTowns));
        }
        needTiers(m).forEach((need, tiers) -> {
            long all = tiers.values().stream().mapToLong(Long::longValue).sum();
            tiers.forEach((resource, n) -> out.put("needs." + need + "." + resource + "_share",
                    round(n / (double) Math.max(1, all))));
        });
    }

    static void warnings(ProductionReport.Model m, Map<String, Double> metrics, List<String> out) {
        for (Edge e : edges(m)) {
            if (!e.runsIt()) {
                out.add(e.town() + ": makes " + e.recipe() + " at x" + Detail.number(round(e.ratio()))
                        + " of the mean labour but only x" + Detail.number(round(e.unitsRatio()))
                        + " of the mean amount");
            }
        }
        List<Sale> sales = sales(m);
        long goodsSold = sales.stream().map(Sale::resource).distinct().count();
        if (goodsSold < TARGET_GOODS_SOLD) {
            out.add("only " + goodsSold + " goods sold at auction (target " + TARGET_GOODS_SOLD + ")");
        }
        long listed = m.auctions.values().stream().filter(a -> a.listedTick >= 0).count();
        if (listed >= 20 && sales.size() / (double) listed < TARGET_SOLD_SHARE) {
            out.add(pct(sales.size() / (double) listed) + " of " + listed + " auctions sold (target over "
                    + pct(TARGET_SOLD_SHARE) + ")");
        }
        Double wuAtCap = metrics.get("labour.wu_at_cap_share_mean");
        if (wuAtCap != null && wuAtCap > TARGET_WU_AT_CAP) {
            out.add("work units at their cap " + pct(wuAtCap) + " of the run on average (target under "
                    + pct(TARGET_WU_AT_CAP) + ")");
        }
        for (ProductionReport.TownData town : m.towns.values()) {
            if (town.snaps.size() >= 2) {
                long start = town.snaps.get(0).pop();
                long end = town.snaps.get(town.snaps.size() - 1).pop();
                if (end < start) {
                    out.add(town.name + ": population ended at " + end + ", below its start of " + start);
                }
            }
        }
    }

    static void section(ProductionReport.Model m, StringBuilder md) {
        md.append("## Land and trade\n\n");
        md.append("What each town's land makes cheap, what moves between lands, and how far prices spread. "
                + "Labour cost is work units per unit made, against the mean of every town that ran the recipe "
                + "(recipes made by at least ").append(MIN_TOWNS).append(" towns, ").append((int) MIN_UNITS)
                .append("+ units).\n\n");
        List<Edge> edges = edges(m);
        if (!edges.isEmpty()) {
            md.append("### Cheapest recipe by town\n\nA town should make more of the recipe its land makes "
                    + "cheapest than the other towns making it do.\n\n| Town | Biome | Cheapest recipe | Labour vs mean | "
                    + "Made vs mean | Specialised |\n|---|---|---|---|---|---|\n");
            for (Edge e : edges) {
                md.append("| ").append(e.town()).append(" | ").append(e.biome().replace("minecraft:", ""))
                        .append(" | ").append(e.recipe()).append(" | x").append(Detail.number(round(e.ratio())))
                        .append(" | x").append(Detail.number(round(e.unitsRatio()))).append(" | ")
                        .append(e.runsIt() ? "yes" : "**no**").append(" |\n");
            }
            md.append('\n');
        }
        List<Sale> sales = sales(m);
        Map<String, String> biome = biomeByName(m);
        Map<String, long[]> flows = new TreeMap<>();
        Map<String, Map<String, Long>> flowGoods = new TreeMap<>();
        for (Sale s : sales) {
            String key = biome.getOrDefault(s.seller(), "?") + " -> " + biome.getOrDefault(s.buyer(), "?");
            long[] f = flows.computeIfAbsent(key, k -> new long[2]);
            f[0]++;
            f[1] += s.quantity();
            flowGoods.computeIfAbsent(key, k -> new TreeMap<>()).merge(s.resource(), s.quantity(), Long::sum);
        }
        md.append("### Trade between lands\n\n");
        if (flows.isEmpty()) {
            md.append("No auction sold.\n\n");
        } else {
            md.append("| Seller -> buyer | Sales | Units | Goods |\n|---|---|---|---|\n");
            flows.forEach((key, f) -> {
                StringBuilder goods = new StringBuilder();
                flowGoods.get(key).entrySet().stream()
                        .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                        .forEach(e -> goods.append(goods.length() > 0 ? ", " : "").append(e.getKey()).append(' ')
                                .append(e.getValue()));
                md.append("| ").append(key).append(" | ").append(f[0]).append(" | ").append(f[1]).append(" | ")
                        .append(goods).append(" |\n");
            });
            md.append('\n');
        }
        md.append("### Made and bought by town\n\n| Town | Goods made | Bought | Sold | Bought share |\n"
                + "|---|---|---|---|---|\n");
        for (ProductionReport.TownData town : m.towns.values()) {
            double made = goods(town.produced);
            long bought = 0;
            long sold = 0;
            for (Sale s : sales) {
                if (s.buyer().equals(town.name)) {
                    bought += s.quantity();
                }
                if (s.seller().equals(town.name)) {
                    sold += s.quantity();
                }
            }
            md.append("| ").append(town.name).append(" | ").append(Detail.number(Math.round(made))).append(" | ")
                    .append(bought).append(" | ").append(sold).append(" | ")
                    .append(made + bought > 0 ? pct(bought / (made + bought)) : "-").append(" |\n");
        }
        md.append('\n');
        List<Spread> spreads = spreads(sales);
        if (!spreads.isEmpty()) {
            md.append("### Price spread\n\nPrice per unit of sold auctions. A wide spread is room for a player to "
                    + "buy low and sell high.\n\n| Good | Sales | Min | Median | Max | Max / min |\n"
                    + "|---|---|---|---|---|---|\n");
            for (Spread s : spreads) {
                md.append("| ").append(s.resource()).append(" | ").append(s.sales()).append(" | ")
                        .append(Detail.number(round(s.min()))).append(" | ").append(Detail.number(round(s.median())))
                        .append(" | ").append(Detail.number(round(s.max()))).append(" | x")
                        .append(Detail.number(round(s.ratio()))).append(" |\n");
            }
            md.append('\n');
        }
        Map<String, Map<String, Long>> tiers = needTiers(m);
        if (!tiers.isEmpty()) {
            md.append("## Needs by tier\n\nShare of every town's need cycles paid with each tier (best tier first "
                    + "in needs.csv).\n\n| Need | Tiers |\n|---|---|\n");
            tiers.forEach((need, byTier) -> {
                long all = byTier.values().stream().mapToLong(Long::longValue).sum();
                List<String> order = new ArrayList<>();
                NeedsRegistry.Need def = NeedsRegistry.get(need);
                if (def != null) {
                    def.tiers().forEach(t -> order.add(t.resourceId()));
                }
                byTier.keySet().stream().filter(r -> !order.contains(r)).forEach(order::add);
                StringBuilder cells = new StringBuilder();
                for (String r : order) {
                    cells.append(cells.length() > 0 ? ", " : "").append(r).append(' ')
                            .append(pct(byTier.getOrDefault(r, 0L) / (double) Math.max(1, all)));
                }
                md.append("| ").append(need).append(" | ").append(cells).append(" |\n");
            });
            md.append('\n');
        }
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private static String pct(double share) {
        return Detail.number(Math.round(share * 1000.0) / 10.0) + "%";
    }
}
