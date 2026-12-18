package com.quackers29.businesscraft.debug.production;


import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The parts of the {@link ProductionReport} that judge a run rather than describe it: what held each
 * town back, how healthy the market was, the warnings, and the flat metrics that baselines, comparisons,
 * seed and sweep tables are built from. Warnings flag behaviour worth a look; they never fail a run.
 */
final class ReportInsights {
    /** A stall shorter than this share of the run is left out of the blocker tables. */
    static final double MIN_BLOCKER_SHARE = 0.01;
    /** Plan #127 targets: wasted research under 15%, money at its cap under 20% of the run. */
    static final double WARN_WASTED_RESEARCH = 0.15;
    static final double WARN_MONEY_AT_CAP = 0.2;
    static final double WARN_UNSOLD_SHARE = 0.9;
    static final int WARN_UNSOLD_MIN_LISTINGS = 20;
    static final int WARN_UNSOLD_RUN = 20;
    static final double WARN_PLATEAU_SHARE = 0.5;
    static final double WARN_GROWTH_BLOCKED = 0.5;
    /** Ticks per real second below which a headless run counts as slow. */
    static final double WARN_TICKS_PER_SECOND = 5_000;
    private static final String GROWTH = "population_growth";
    private static final double AT_CAP = 0.95;

    private ReportInsights() {
    }

    // ---- blockers --------------------------------------------------------------------------------

    /** recipe -> reason -> share of the town's run, for one town. */
    static Map<String, Map<String, Double>> stallShares(ProductionReport.Model m, ProductionReport.TownData town) {
        Map<String, Map<String, Double>> out = new TreeMap<>();
        double span = span(m, town);
        if (span <= 0) {
            return out;
        }
        for (Map.Entry<String, Map<String, Long>> recipe : town.stallTicks.entrySet()) {
            for (Map.Entry<String, Long> reason : recipe.getValue().entrySet()) {
                out.computeIfAbsent(recipe.getKey(), k -> new TreeMap<>())
                        .put(reason.getKey().isEmpty() ? "?" : reason.getKey(), reason.getValue() / span);
            }
        }
        return out;
    }

    private static double span(ProductionReport.Model m, ProductionReport.TownData town) {
        long start = town.snaps.isEmpty() ? m.firstTick : town.snaps.get(0).tick();
        return Math.max(0, m.lastTick - start);
    }

    static void blockers(ProductionReport.Model m, StringBuilder md) {
        md.append("## What holds each town back\n\n");
        md.append("Share of each town's run that a recipe spent stalled, by reason. A `condition:` reason names ")
                .append("the first condition that did not hold; `missing_input:` and `output_full:` name the ")
                .append("resource. Stalls under ").append(pct(MIN_BLOCKER_SHARE)).append(" are left out.\n\n");
        md.append("### Population growth\n\n| Town | Growing or idle | Held back by |\n|---|---|---|\n");
        for (ProductionReport.TownData town : m.towns.values()) {
            Map<String, Double> growth = stallShares(m, town).getOrDefault(GROWTH, Map.of());
            double stalled = growth.values().stream().mapToDouble(Double::doubleValue).sum();
            md.append("| ").append(town.name).append(" | ").append(pct(Math.max(0, 1 - stalled))).append(" | ")
                    .append(reasons(growth)).append(" |\n");
        }
        md.append("\n### Every recipe (mean over towns)\n\n| Recipe | Reason | Mean share | Towns |\n|---|---|---|---|\n");
        Map<String, double[]> byKey = new TreeMap<>();
        for (ProductionReport.TownData town : m.towns.values()) {
            for (Map.Entry<String, Map<String, Double>> recipe : stallShares(m, town).entrySet()) {
                for (Map.Entry<String, Double> reason : recipe.getValue().entrySet()) {
                    double[] acc = byKey.computeIfAbsent(recipe.getKey() + "|" + reason.getKey(), k -> new double[2]);
                    acc[0] += reason.getValue();
                    acc[1]++;
                }
            }
        }
        int n = Math.max(1, m.towns.size());
        boolean any = false;
        for (Map.Entry<String, double[]> entry : byKey.entrySet()) {
            double mean = entry.getValue()[0] / n;
            if (mean < MIN_BLOCKER_SHARE) {
                continue;
            }
            any = true;
            String[] parts = entry.getKey().split("\\|", 2);
            md.append("| ").append(parts[0]).append(" | `").append(parts[1]).append("` | ").append(pct(mean))
                    .append(" | ").append((int) entry.getValue()[1]).append(" |\n");
        }
        if (!any) {
            md.append("| - | nothing stalled | - | - |\n");
        }
        md.append('\n');
    }

    private static String reasons(Map<String, Double> shares) {
        List<Map.Entry<String, Double>> sorted = new ArrayList<>(shares.entrySet());
        sorted.removeIf(e -> e.getValue() < MIN_BLOCKER_SHARE);
        sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        if (sorted.isEmpty()) {
            return "-";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Math.min(3, sorted.size()); i++) {
            if (i > 0) {
                out.append(", ");
            }
            out.append('`').append(sorted.get(i).getKey()).append("` ").append(pct(sorted.get(i).getValue()));
        }
        return out.toString();
    }

    // ---- market health ---------------------------------------------------------------------------

    record MarketRow(String resource, long listed, long sold, long unsold, int longestUnsoldRun,
            double listingsPerHour, double overSell, double underBuy, Double priceStart, Double priceEnd,
            Double priceMin, Double priceMax) {
        double unsoldShare() {
            return listed == 0 ? 0 : (double) unsold / listed;
        }
    }

    static List<MarketRow> market(ProductionReport.Model m) {
        Map<String, long[]> counts = new TreeMap<>();
        Map<String, Integer> run = new TreeMap<>();
        Map<String, Integer> longest = new TreeMap<>();
        // In listing order, so a streak is consecutive in time whatever order the log first named them in
        List<ProductionReport.Auction> listed = new java.util.ArrayList<>(m.auctions.values());
        listed.sort(java.util.Comparator.comparingLong((ProductionReport.Auction a) -> a.listedTick)
                .thenComparing(a -> a.id));
        for (ProductionReport.Auction a : listed) {
            if (a.resource.isEmpty() || a.listedTick < 0) {
                continue;
            }
            long[] c = counts.computeIfAbsent(a.resource, k -> new long[3]);
            c[0]++;
            String key = a.seller + "|" + a.resource;
            if (!a.winner.isEmpty()) {
                c[1]++;
                run.put(key, 0);
            } else if (!a.end.isEmpty()) {
                c[2]++;
                int streak = run.merge(key, 1, Integer::sum);
                longest.merge(a.resource, streak, Math::max);
            }
        }
        Map<String, long[]> levels = new TreeMap<>();
        for (ProductionReport.TownData town : m.towns.values()) {
            for (ProductionReport.Snap s : town.snaps) {
                for (Map.Entry<String, Double> cap : s.caps().entrySet()) {
                    if (cap.getValue() <= 0) {
                        continue;
                    }
                    String id = cap.getKey();
                    long[] l = levels.computeIfAbsent(id, k -> new long[3]);
                    double stock = s.stock().getOrDefault(id, 0.0);
                    l[0]++;
                    if (s.sellAt().containsKey(id) && stock > s.sellAt().get(id)) {
                        l[1]++;
                    }
                    if (s.buyAt().containsKey(id) && stock < s.buyAt().get(id)) {
                        l[2]++;
                    }
                }
            }
        }
        Map<String, List<Double>> prices = new TreeMap<>();
        for (Object[] row : m.market) {
            @SuppressWarnings("unchecked")
            Map<String, String> p = (Map<String, String>) row[1];
            for (Map.Entry<String, String> entry : p.entrySet()) {
                try {
                    prices.computeIfAbsent(entry.getKey(), k -> new ArrayList<>())
                            .add(Double.parseDouble(entry.getValue()));
                } catch (NumberFormatException ignored) {
                    // A blank price is left out.
                }
            }
        }
        Set<String> resources = new TreeSet<>(counts.keySet());
        resources.addAll(levels.keySet());
        double hours = Math.max(1e-9, m.hours(m.lastTick));
        List<MarketRow> out = new ArrayList<>();
        for (String r : resources) {
            long[] c = counts.getOrDefault(r, new long[3]);
            long[] l = levels.getOrDefault(r, new long[3]);
            List<Double> p = prices.getOrDefault(r, List.of());
            out.add(new MarketRow(r, c[0], c[1], c[2], longest.getOrDefault(r, 0), c[0] / hours,
                    l[0] == 0 ? 0 : (double) l[1] / l[0], l[0] == 0 ? 0 : (double) l[2] / l[0],
                    p.isEmpty() ? null : p.get(0), p.isEmpty() ? null : p.get(p.size() - 1),
                    p.isEmpty() ? null : p.stream().mapToDouble(Double::doubleValue).min().getAsDouble(),
                    p.isEmpty() ? null : p.stream().mapToDouble(Double::doubleValue).max().getAsDouble()));
        }
        return out;
    }

    static void marketHealth(ProductionReport.Model m, StringBuilder md) {
        md.append("## Market health\n\n");
        md.append("*Unsold*: auctions that ended with no winner. *Longest unsold run*: most auctions in a row one ")
                .append("seller listed for the resource with none sold. *Relist pauses*: times a seller stopped listing it after ")
                .append("unsold auctions in a row. *Over sell target* and *under buy target*: ")
                .append("share of town snapshots with stock above the town's sell target (it may list) or below its ")
                .append("buy target (it bids): supply against demand.\n\n");
        md.append("| Resource | Listed | Sold | Unsold share | Longest unsold run | Listings / h | Relist pauses | Over sell target | Under buy target | Price start | Price end | Price range |\n");
        md.append("|---|---|---|---|---|---|---|---|---|---|---|---|\n");
        for (MarketRow r : market(m)) {
            md.append("| ").append(r.resource()).append(" | ").append(r.listed()).append(" | ").append(r.sold())
                    .append(" | ").append(r.listed() == 0 ? "-" : pct(r.unsoldShare())).append(" | ")
                    .append(r.longestUnsoldRun()).append(" | ").append(Detail.number(round(r.listingsPerHour())))
                    .append(" | ").append(m.relistPauses.getOrDefault(r.resource(), 0L)).append(" | ").append(pct(r.overSell())).append(" | ").append(pct(r.underBuy())).append(" | ")
                    .append(price(r.priceStart())).append(" | ").append(price(r.priceEnd())).append(" | ")
                    .append(r.priceMin() == null ? "-" : price(r.priceMin()) + " to " + price(r.priceMax()))
                    .append(" |\n");
        }
        md.append('\n');
    }

    private static String price(Double value) {
        return value == null ? "-" : Detail.number(round(value));
    }

    // ---- metrics ---------------------------------------------------------------------------------

    /**
     * Flat numbers for baselines and comparisons. Keys under {@code perf.} depend on the machine and are
     * never baselined.
     */
    static Map<String, Double> metrics(ProductionReport.Model m, List<ProductionReport.Check> checks) {
        Map<String, Double> out = new TreeMap<>();
        out.put("run.production_hours", round(m.hours(m.lastTick)));
        out.put("run.towns", (double) m.towns.size());
        if (m.rowsByType.containsKey(ProductionEvent.TOURIST_ARRIVAL) || m.run.containsKey("network")) {
            out.put("visits.arrivals", m.towns.values().stream().mapToDouble(t -> t.arrivals).sum());
            out.put("visits.distance", round(m.towns.values().stream().mapToDouble(t -> t.visitorDistance).sum()));
            out.put("visits.fares", m.towns.values().stream().mapToDouble(t -> t.fares).sum());
            out.put("visits.routes_served", (double) m.visitsByRoute.size());
            m.visitsByRoute.forEach((route, count) -> out.put("visits.route." + route.replace(">", "."), count.doubleValue()));
            out.put("visits.treasury", m.towns.values().stream().mapToDouble(t -> t.tourismMoney).sum());
        }
        out.put("run.events_rows", (double) m.rows);
        for (Map.Entry<String, Long> entry : m.rowsByType.entrySet()) {
            out.put("run.rows." + entry.getKey(), (double) entry.getValue());
        }
        out.put("perf.events_mb", round(m.eventsBytes / 1_048_576.0));
        for (Map.Entry<String, Double> entry : m.runMetrics.entrySet()) {
            out.put(entry.getKey(), round(entry.getValue()));
        }
        out.put("checks.failed", (double) checks.stream().filter(c -> !c.passed()).count());

        List<Double> pops = new ArrayList<>();
        double wastedAll = 0;
        double boughtAll = 0;
        double atCapSum = 0;
        double wuAtCapSum = 0;
        double wageSum = 0;
        long wageSnaps = 0;
        Map<String, Double> levels = new TreeMap<>();
        Map<String, Double> blocked = new TreeMap<>();
        for (ProductionReport.TownData town : m.towns.values()) {
            String t = "town." + town.name.replace(' ', '_') + ".";
            long wasted = town.buys.stream().filter(b -> "no".equals(b.binding())).count();
            boughtAll += town.buys.size();
            wastedAll += wasted;
            out.put(t + "research_bought", (double) town.buys.size());
            out.put(t + "research_wasted", (double) wasted);
            town.produced.forEach((k, v) -> out.merge("produced." + k, round(v), Double::sum));
            town.consumed.forEach((k, v) -> out.merge("consumed." + k, round(v), Double::sum));
            town.completions.forEach((k, v) -> out.merge("completions." + k, (double) v, Double::sum));
            for (Map.Entry<String, Map<String, Double>> recipe : stallShares(m, town).entrySet()) {
                for (Map.Entry<String, Double> reason : recipe.getValue().entrySet()) {
                    blocked.merge("blocked." + recipe.getKey() + "." + reason.getKey(), reason.getValue(),
                            Double::sum);
                }
            }
            if (town.snaps.isEmpty()) {
                continue;
            }
            ProductionReport.Snap last = town.snaps.get(town.snaps.size() - 1);
            pops.add((double) last.pop());
            out.put(t + "pop_end", (double) last.pop());
            out.put(t + "pop_cap_end", round(last.popCap()));
            out.put(t + "happiness_end", round(last.happiness()));
            out.put(t + "money_end", round(ProductionReport.Model.held(last, "money")));
            int atCap = 0;
            for (ProductionReport.Snap s : town.snaps) {
                double cap = s.caps().getOrDefault("money", 0.0);
                if (cap > 0 && s.stock().getOrDefault("money", 0.0) >= AT_CAP * cap) {
                    atCap++;
                }
            }
            double share = (double) atCap / town.snaps.size();
            atCapSum += share;
            out.put(t + "money_at_cap_share", round(share));
            int wuAtCap = 0;
            for (ProductionReport.Snap s : town.snaps) {
                if (s.wuCap() > 0 && s.wu() >= s.wuCap()) {
                    wuAtCap++;
                }
                wageSum += s.wage();
                wageSnaps++;
            }
            double wuShare = (double) wuAtCap / town.snaps.size();
            wuAtCapSum += wuShare;
            out.put(t + "wu_at_cap_share", round(wuShare));
            out.put(t + "wage_end", round(last.wage()));
            last.levels().forEach((k, v) -> levels.merge("levels." + k, (double) v, Double::sum));
        }
        int n = Math.max(1, m.towns.size());
        blocked.forEach((k, v) -> out.put(k, round(v / n)));
        // Time recipes spent short of a material (not labour), summed over recipes: what buying should shorten
        double material = 0;
        for (Map.Entry<String, Double> e : blocked.entrySet()) {
            if (e.getKey().contains(".missing_input:") && !e.getKey().endsWith(".missing_input:wu")) {
                material += e.getValue() / n;
            }
        }
        out.put("stalls.material_share", round(material));
        out.putAll(levels);
        out.put("research.bought", boughtAll);
        out.put("research.wasted", wastedAll);
        out.put("research.wasted_share", boughtAll == 0 ? 0 : round(wastedAll / boughtAll));
        out.put("money.at_cap_share_mean", round(atCapSum / n));
        out.put("labour.wu_at_cap_share_mean", round(wuAtCapSum / n));
        out.put("labour.wage_mean", wageSnaps == 0 ? 0 : round(wageSum / wageSnaps));
        out.put("contracts.price_limit_rows", (double) m.priceLimitRows);
        out.put("contracts.distress_sales", (double) m.distressSales);
        out.put("contracts.urgent_bids", (double) m.urgentBids);
        if (!pops.isEmpty()) {
            out.put("pop.end_total", pops.stream().mapToDouble(Double::doubleValue).sum());
            out.put("pop.end_min", pops.stream().mapToDouble(Double::doubleValue).min().getAsDouble());
            out.put("pop.end_max", pops.stream().mapToDouble(Double::doubleValue).max().getAsDouble());
        }
        long won = 0;
        long delivered = 0;
        long noBids = 0;
        for (ProductionReport.Auction a : m.auctions.values()) {
            if (!a.winner.isEmpty()) {
                won++;
            }
            if ("delivered".equals(a.end)) {
                delivered++;
            }
            if (a.bids == 0 && !a.end.isEmpty()) {
                noBids++;
            }
        }
        out.put("contracts.listed", (double) m.auctions.size());
        out.put("contracts.won", (double) won);
        out.put("contracts.delivered", (double) delivered);
        out.put("contracts.no_bids", (double) noBids);
        for (MarketRow r : market(m)) {
            if (r.listed() > 0) {
                out.put("market." + r.resource() + ".listed", (double) r.listed());
                out.put("market." + r.resource() + ".sold", (double) r.sold());
                out.put("market." + r.resource() + ".unsold_share", round(r.unsoldShare()));
                out.put("market." + r.resource() + ".longest_unsold_run", (double) r.longestUnsoldRun());
            }
            long pauses = m.relistPauses.getOrDefault(r.resource(), 0L);
            if (pauses > 0) {
                out.put("market." + r.resource() + ".relist_pauses", (double) pauses);
            }
            out.put("market." + r.resource() + ".over_sell_share", round(r.overSell()));
            out.put("market." + r.resource() + ".under_buy_share", round(r.underBuy()));
            if (r.priceEnd() != null) {
                out.put("price." + r.resource() + ".end", round(r.priceEnd()));
            }
        }
        return out;
    }

    // ---- warnings --------------------------------------------------------------------------------

    static List<String> warnings(ProductionReport.Model m, Map<String, Double> metrics) {
        List<String> out = new ArrayList<>();
        for (ProductionReport.TownData town : m.towns.values()) {
            String t = "town." + town.name.replace(' ', '_') + ".";
            double bought = metrics.getOrDefault(t + "research_bought", 0.0);
            double wasted = metrics.getOrDefault(t + "research_wasted", 0.0);
            if (bought >= 4 && wasted / bought > WARN_WASTED_RESEARCH) {
                out.add(town.name + ": " + pct(wasted / bought) + " of research raised a limit that was not binding");
            }
            double atCap = metrics.getOrDefault(t + "money_at_cap_share", 0.0);
            if (atCap > WARN_MONEY_AT_CAP) {
                out.add(town.name + ": money at its cap " + pct(atCap) + " of the run");
            }
            Map<String, Double> growth = stallShares(m, town).getOrDefault(GROWTH, Map.of());
            double held = growth.values().stream().mapToDouble(Double::doubleValue).sum();
            if (held > WARN_GROWTH_BLOCKED) {
                out.add(town.name + ": population growth held back " + pct(held) + " of the run (" + reasons(growth)
                        + ")");
            }
            if (!town.snaps.isEmpty()) {
                long plateau = 0;
                long start = town.snaps.get(0).tick();
                long last = town.snaps.get(0).pop();
                for (ProductionReport.Snap s : town.snaps) {
                    if (s.pop() != last) {
                        last = s.pop();
                        start = s.tick();
                    }
                    plateau = Math.max(plateau, s.tick() - start);
                }
                double share = plateau / Math.max(1.0, span(m, town));
                if (share > WARN_PLATEAU_SHARE) {
                    out.add(town.name + ": population flat for " + pct(share) + " of the run");
                }
                if (town.snaps.get(town.snaps.size() - 1).pop() <= 5) {
                    out.add(town.name + ": ends with " + town.snaps.get(town.snaps.size() - 1).pop() + " people");
                }
            }
        }
        for (MarketRow r : market(m)) {
            if (r.listed() >= WARN_UNSOLD_MIN_LISTINGS && r.unsoldShare() > WARN_UNSOLD_SHARE) {
                out.add(r.resource() + ": " + pct(r.unsoldShare()) + " of " + r.listed() + " auctions went unsold");
            }
            if (r.longestUnsoldRun() >= WARN_UNSOLD_RUN) {
                out.add(r.resource() + ": one seller listed it " + r.longestUnsoldRun() + " times in a row with no sale");
            }
        }
        Set<String> unlocked = new TreeSet<>();
        for (ProductionReport.TownData town : m.towns.values()) {
            unlocked.addAll(town.stallTicks.keySet());
            unlocked.addAll(town.completions.keySet());
        }
        for (String recipe : unlocked) {
            if (metrics.getOrDefault("completions." + recipe, 0.0) == 0) {
                out.add(recipe + ": never completed in any town");
            }
        }
        Double tps = metrics.get("perf.ticks_per_second");
        if (tps != null && tps < WARN_TICKS_PER_SECOND) {
            out.add("slow run: " + Detail.number(round(tps)) + " ticks per second (budget "
                    + Detail.number(WARN_TICKS_PER_SECOND) + ")");
        }
        return out;
    }

    static void warningsSection(StringBuilder md, List<String> warnings) {
        md.append("## Warnings\n\n");
        if (warnings.isEmpty()) {
            md.append("None.\n\n");
            return;
        }
        md.append("Behaviour worth a look; warnings never fail a run.\n\n");
        for (String w : warnings) {
            md.append("- ").append(w).append('\n');
        }
        md.append('\n');
    }

    // ---- helpers ---------------------------------------------------------------------------------

    static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    static String pct(double share) {
        return Math.round(share * 1000.0) / 10.0 + "%";
    }
}
