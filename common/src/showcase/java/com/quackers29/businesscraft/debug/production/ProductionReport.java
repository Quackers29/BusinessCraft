package com.quackers29.businesscraft.debug.production;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Turns one production event CSV into {@code production-report-*.md}, plus a per-town time series
 * ({@code production-timeseries-*.csv}) and one row per auction ({@code production-contracts-*.csv}).
 *
 * <p>The report is built only from the event rows, so the headless run and the live world produce the
 * same report. It has two parts:
 * <ul>
 *   <li><b>Hard checks</b> that a correct economy never breaks (negative stock, stock over its cap that
 *       no contract explains, population or work units over their caps, happiness outside 0 to 100,
 *       non-finite numbers, contract rows that disagree on the winning bid, money that does not
 *       reconcile). {@code ProductionSimulationTest} fails when one of them fails.</li>
 *   <li><b>Behaviour</b> sections that describe what the towns did. They are printed, not failed.</li>
 * </ul>
 *
 * <p>Time is shown in production-hours: one real hour of play at default settings (72,000 ticks at time
 * scale 1), so runs at different time scales line up.
 */
public final class ProductionReport {
    /** Ticks in one real hour of play at time scale 1. */
    public static final double TICKS_PER_PRODUCTION_HOUR = 72_000.0;
    private static final String CURRENCY = "money";
    /** A town at this share of a cap or more counts as "at" it. */
    private static final double AT_CAP = 0.95;
    private static final double MONEY_TOLERANCE = 1.0;
    /** Fractional recipe amounts are carried between cycles, so stock can trail the logged flows by under 1. */
    private static final double STOCK_TOLERANCE = 1.0;
    private static final int MAX_VIOLATIONS_SHOWN = 5;
    private static final int TIMELINE_MAX = 40;

    private ProductionReport() {
    }

    /** One hard check. */
    public record Check(String name, boolean passed, String detail) {
        public static Check of(String name, List<String> violations, String passDetail) {
            if (violations.isEmpty()) {
                return new Check(name, true, passDetail);
            }
            StringBuilder detail = new StringBuilder(violations.size() + " violation(s): ");
            for (int i = 0; i < Math.min(MAX_VIOLATIONS_SHOWN, violations.size()); i++) {
                if (i > 0) {
                    detail.append("; ");
                }
                detail.append(violations.get(i));
            }
            if (violations.size() > MAX_VIOLATIONS_SHOWN) {
                detail.append("; ...");
            }
            return new Check(name, false, detail.toString());
        }
    }

    /**
     * @param viewer the interactive {@code production-viewer-*.html}, or null when it could not be written
     */
    public record Result(Path report, Path timeSeries, Path contracts, List<Check> checks, Path metricsFile,
            Map<String, Double> metrics, List<String> warnings, Path viewer) {
        public boolean allPassed() {
            return checks.stream().allMatch(Check::passed);
        }

        public List<Check> failures() {
            return checks.stream().filter(check -> !check.passed()).toList();
        }
    }

    /**
     * Reads {@code events} and writes the report to {@code report}, the time series and contract CSVs
     * beside it. {@code extraChecks} (checks only the caller can make) are listed with the others.
     */
    public static Result write(Path events, Path report, List<Check> extraChecks, long droppedShortStalls,
            long mergedWorkUnitChanges) throws IOException {
        return write(events, report, extraChecks, droppedShortStalls, mergedWorkUnitChanges, Map.of());
    }

    /**
     * @param runMetrics numbers only the caller knows (wall time, contract board size), added to the
     *                   metrics file and the warnings
     */
    public static Result write(Path events, Path report, List<Check> extraChecks, long droppedShortStalls,
            long mergedWorkUnitChanges, Map<String, Double> runMetrics) throws IOException {
        Analysis analysis = analyse(events, extraChecks, runMetrics);
        Model model = analysis.model();
        List<Check> checks = analysis.checks();
        Map<String, Double> metrics = analysis.metrics();
        List<String> warnings = analysis.warnings();
        String base = report.getFileName().toString().replace("production-report-", "").replace(".md", "");
        Path series = report.resolveSibling("production-timeseries-" + base + ".csv");
        Path contracts = report.resolveSibling("production-contracts-" + base + ".csv");
        Path metricsFile = report.resolveSibling("production-metrics-" + base + ".csv");
        Files.writeString(series, model.timeSeriesCsv(), StandardCharsets.UTF_8);
        Files.writeString(contracts, model.contractsCsv(), StandardCharsets.UTF_8);
        ProductionMetrics.write(metricsFile, metrics);
        Path viewer = report.resolveSibling("production-viewer-" + base + ".html");
        try {
            long started = System.nanoTime();
            ProductionHtmlViewer.write(viewer, analysis);
            System.out.println("Production viewer: " + viewer.toAbsolutePath() + " ("
                    + (System.nanoTime() - started) / 1_000_000 + " ms, " + Files.size(viewer) / 1024 + " KB)");
        } catch (IOException | RuntimeException e) {
            // The viewer is a convenience: a failure must not lose the report or its checks.
            System.err.println("Production viewer not written: " + e);
            viewer = null;
        }
        Files.writeString(report, model.markdown(events, checks, droppedShortStalls, mergedWorkUnitChanges,
                series, contracts, warnings, viewer), StandardCharsets.UTF_8);
        return new Result(report, series, contracts, checks, metricsFile, metrics, warnings, viewer);
    }

    /** A read event log with its checks, metrics and warnings: everything the report and viewer show. */
    record Analysis(Model model, List<Check> checks, Map<String, Double> metrics, List<String> warnings) {
    }

    static Analysis analyse(Path events, List<Check> extraChecks, Map<String, Double> runMetrics) throws IOException {
        Model model = Model.read(events);
        model.eventsBytes = Files.size(events);
        return analyse(model, extraChecks, runMetrics);
    }

    /** Use the same checks and scoring as a full CSV run, retaining only the metric table and verdict. */
    static Result compact(Model model, Path report, List<Check> extra, Map<String, Double> metrics) throws IOException {
        model.closeOpenStalls();
        Analysis analysis = analyse(model, extra, metrics);
        Path table = report.resolveSibling(report.getFileName().toString()
                .replace("production-report-", "production-metrics-").replace(".md", ".csv"));
        ProductionMetrics.write(table, analysis.metrics());
        StringBuilder text = new StringBuilder("# Economy checks\n\n");
        for (Check check : analysis.checks()) {
            text.append(check.passed() ? "- PASS " : "- FAIL ").append(check.name())
                    .append(" — ").append(check.detail()).append('\n');
        }
        analysis.warnings().forEach(w -> text.append("- Warning — ").append(w).append('\n'));
        Files.writeString(report, text);
        return new Result(report, null, null, analysis.checks(), table, analysis.metrics(), analysis.warnings(), null);
    }

    private static Analysis analyse(Model model, List<Check> extraChecks, Map<String, Double> runMetrics) {
        model.runMetrics.putAll(runMetrics);
        List<Check> checks = new ArrayList<>(model.checks());
        checks.addAll(extraChecks);
        Map<String, Double> metrics = ReportInsights.metrics(model, checks);
        EconomyInsights.metrics(model, metrics);
        List<String> warnings = new ArrayList<>(ReportInsights.warnings(model, metrics));
        EconomyInsights.warnings(model, metrics, warnings);
        metrics.put("warnings.count", (double) warnings.size());
        return new Analysis(model, checks, metrics, warnings);
    }

    // ---- model -----------------------------------------------------------------------------------

    record Snap(long tick, long pop, double popCap, long wu, long wuCap, double happiness, int border,
            boolean borderCanGrow, Double foodCeiling, String research, Map<String, Integer> levels,
            Map<String, Double> stock, Map<String, Double> caps, Map<String, Double> escrow, String kit,
            Map<String, Double> buyAt, Map<String, Double> sellAt, Map<String, Double> usePerHour, double wage, long tourists, long touristCap, Map<String, Double> prices) {
    }

    record Buy(long tick, String node, int level, Map<String, Double> cost, String score, String alt,
            String raises, String binding) {
    }

    static final class TownData {
        final String id;
        String name;
        String kit = "";
        String biome = "";
        final List<Snap> snaps = new ArrayList<>();
        /** recipe -> {work units used, goods made} */
        final Map<String, double[]> recipeLabour = new TreeMap<>();
        /** need -> tier resource -> cycles paid with it */
        final Map<String, Map<String, Long>> needTierCycles = new TreeMap<>();
        final Map<String, Long> completions = new TreeMap<>();
        final Map<String, Double> produced = new TreeMap<>();
        final Map<String, Double> consumed = new TreeMap<>();
        final List<Buy> buys = new ArrayList<>();
        /** recipe -> reason -> stalled ticks */
        final Map<String, Map<String, Long>> stallTicks = new TreeMap<>();
        final Map<String, long[]> openStallStart = new TreeMap<>();
        final Map<String, String> openStallReason = new TreeMap<>();
        /** running sum of money flows (recipes, research, contracts, courier fees) in file order */
        double moneyRunning;
        double moneyAtFirstSnap = Double.NaN;
        double moneyAtLastSnap;
        double taxes;
        double recipeMoneySpent;
        double researchMoney;
        double contractIncome;
        double contractSpent;
        double courierFees;
        double playerMoney;
        double tourismMoney;
        long arrivals;
        double visitorDistance;
        long fares;
        /** running sum of every resource's flows (recipes, research, contracts, player trades) in file order */
        final Map<String, Double> flow = new TreeMap<>();
        Map<String, Double> flowAtFirstSnap;
        Map<String, Double> flowAtLastSnap = Map.of();
        /** first tick this town could legitimately hold more of a resource than its cap */
        final Map<String, Long> overCapAllowedFrom = new TreeMap<>();

        TownData(String id, String name) {
            this.id = id;
            this.name = name;
        }

        void allowOverCap(String resource, long tick) {
            overCapAllowedFrom.merge(resource, tick, Math::min);
        }

        void flow(String resource, double amount) {
            if (resource != null && !resource.isEmpty() && amount != 0) {
                flow.merge(resource, amount, Double::sum);
            }
        }
    }

    static final class Auction {
        String id;
        String resource = "";
        long quantity;
        String seller = "";
        double asking;
        long listedTick = -1;
        int bids;
        String winner = "";
        double winningBid = Double.NaN;
        long wonTick = -1;
        String carrier = "";
        double dispatchedPrice = Double.NaN;
        long deliveredTick = -1;
        double deliveredPrice = Double.NaN;
        long courierFee;
        String end = "";
    }

    static final class Model {
        final Map<String, String> run = new LinkedHashMap<>();
        final Map<String, TownData> towns = new LinkedHashMap<>();
        final Map<String, Long> visitsByRoute = new TreeMap<>();
        final List<String> invalidFares = new ArrayList<>();
        final Map<String, Auction> auctions = new LinkedHashMap<>();
        final List<Object[]> market = new ArrayList<>();
        /** Times a town stopped listing a resource after unsold auctions in a row, by resource. */
        final Map<String, Long> relistPauses = new TreeMap<>();
        /** Asks below the seller's own floor and bids above the buyer's own limit (economy step 3). */
        final List<String> priceLimitBreaks = new ArrayList<>();
        long priceLimitRows;
        /** Asks below the seller's own cost: storage or cash pressure let it sell cheaper. */
        long distressSales;
        /** Bids above the buyer's own cost: a shortfall it could not refill fast enough. */
        long urgentBids;
        final List<String> negativeStock = new ArrayList<>();
        final List<String> nonFinite = new ArrayList<>();
        long firstTick = Long.MAX_VALUE;
        long lastTick;
        long rows;
        long eventsBytes;
        final Map<String, Double> runMetrics = new TreeMap<>();
        final Map<String, Long> rowsByType = new TreeMap<>();

        static Model read(Path events) throws IOException {
            Model model = new Model();
            try (BufferedReader reader = Files.newBufferedReader(events, StandardCharsets.UTF_8)) {
                String header = reader.readLine();
                if (header == null) {
                    return model;
                }
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank()) {
                        model.absorb(Csv.parse(line));
                    }
                }
            }
            model.closeOpenStalls();
            return model;
        }

        double timeScale() {
            try {
                return Double.parseDouble(run.getOrDefault("time_scale", "1"));
            } catch (NumberFormatException e) {
                return 1.0;
            }
        }

        double hours(long tick) {
            return tick * timeScale() / TICKS_PER_PRODUCTION_HOUR;
        }

        void absorb(List<String> row) {
            if (row.size() < 9) {
                return;
            }
            rows++;
            long tick = parseLong(row.get(1));
            String townName = row.get(2);
            String townId = row.get(3);
            String type = row.get(4);
            String subject = row.get(5);
            Map<String, String> details = ProductionEventLog.parseDetails(row.get(7));
            String stock = row.get(8);
            firstTick = Math.min(firstTick, tick);
            lastTick = Math.max(lastTick, tick);
            rowsByType.merge(type, 1L, Long::sum);
            for (String field : List.of(row.get(6), row.get(7), stock)) {
                if (field.contains("NaN") || field.contains("Infinity")) {
                    nonFinite.add(townName + " " + type + " @" + tick + ": " + field);
                }
            }
            if (ProductionEvent.RUN_INFO.equals(type)) {
                run.putAll(details);
                return;
            }
            if (ProductionEvent.MARKET_SNAPSHOT.equals(type)) {
                market.add(new Object[] {tick, details});
                return;
            }
            if (townId.isEmpty()) {
                return;
            }
            TownData town = towns.computeIfAbsent(townId, id -> new TownData(id, townName));
            if (!townName.isEmpty()) {
                town.name = townName;
            }
            for (Map.Entry<String, Double> entry : numbers(stock, ';', '=').entrySet()) {
                if (entry.getValue() < 0) {
                    negativeStock.add(town.name + " " + entry.getKey() + "=" + Detail.number(entry.getValue())
                            + " @" + tick + " (" + type + ")");
                }
            }
            switch (type) {
                case ProductionEvent.TOWN_CREATED -> town.biome = details.getOrDefault("biome", "");
                case ProductionEvent.STATE_SNAPSHOT -> {
                    if (!details.getOrDefault("biome", "").isEmpty()) {
                        town.biome = details.get("biome");
                    }
                    town.snaps.add(snap(tick, details, stock));
                    if (Double.isNaN(town.moneyAtFirstSnap)) {
                        town.moneyAtFirstSnap = town.moneyRunning;
                        town.flowAtFirstSnap = new TreeMap<>(town.flow);
                    }
                    town.moneyAtLastSnap = town.moneyRunning;
                    town.flowAtLastSnap = new TreeMap<>(town.flow);
                }
                case ProductionEvent.RECIPE_COMPLETED -> {
                    town.completions.merge(subject, 1L, Long::sum);
                    Map<String, Double> in = numbers(details.get("inputs"), ',', ':');
                    Map<String, Double> out = numbers(details.get("outputs"), ',', ':');
                    in.forEach((k, v) -> town.consumed.merge(k, v, Double::sum));
                    out.forEach((k, v) -> town.produced.merge(k, v, Double::sum));
                    double[] labour = town.recipeLabour.computeIfAbsent(subject, k -> new double[2]);
                    labour[0] += in.getOrDefault("wu", 0.0);
                    labour[1] += EconomyInsights.goods(out);
                    if (com.quackers29.businesscraft.production.NeedsRegistry.isNeed(subject)) {
                        for (String resource : in.keySet()) {
                            if (!"wu".equals(resource)) {
                                town.needTierCycles.computeIfAbsent(subject, k -> new TreeMap<>())
                                        .merge(resource, 1L, Long::sum);
                            }
                        }
                    }
                    in.forEach((k, v) -> town.flow(k, -v));
                    out.forEach(town::flow);
                    double moneyIn = out.getOrDefault(CURRENCY, 0.0);
                    double moneyOut = in.getOrDefault(CURRENCY, 0.0);
                    town.taxes += moneyIn;
                    town.recipeMoneySpent += moneyOut;
                    town.moneyRunning += moneyIn - moneyOut;
                }
                case ProductionEvent.RECIPE_STALLED -> {
                    endStall(town, subject, tick);
                    town.openStallStart.put(subject, new long[] {tick});
                    town.openStallReason.put(subject, details.getOrDefault("reason", ""));
                }
                case ProductionEvent.RECIPE_RESUMED -> endStall(town, subject, tick);
                case ProductionEvent.RELIST_PAUSED -> relistPauses.merge(subject, 1L, Long::sum);
                case ProductionEvent.PRICE_LIMIT -> {
                    priceLimitRows++;
                    String limitText = details.getOrDefault("limit", "inf");
                    String ownText = details.getOrDefault("own", "none");
                    double price = parseDouble(row.get(6));
                    boolean ask = "ask".equals(details.get("kind"));
                    if (!"inf".equals(limitText)) {
                        double limit = parseDouble(limitText);
                        // An ask is a float, a bid a whole number of emeralds: allow their rounding
                        boolean broken = ask ? price < limit * (1 - 1e-5) - 1e-6 : price > limit + 1e-3; // ContractPricing rounds a bid with a 0.001 tolerance
                        if (broken) {
                            priceLimitBreaks.add(town.name + " " + details.get("kind") + " " + subject + " "
                                    + Detail.number(price) + (ask ? " below its floor " : " above its limit ")
                                    + Detail.number(limit) + " (" + details.get("reason") + ") @" + tick);
                        }
                    }
                    if (!"none".equals(ownText)) {
                        double own = parseDouble(ownText);
                        if (ask && price < own * (1 - 1e-5) - 1e-6) {
                            distressSales++;
                        } else if (!ask && price > own + 1e-6) {
                            urgentBids++;
                        }
                    }
                }
                case ProductionEvent.TOURIST_ARRIVAL -> {
                    double credit = parseDouble(details.get("credit"));
                    long riders = parseLong(row.get(6));
                    town.arrivals += riders;
                    double distance = parseDouble(details.get("distance"));
                    long fare = parseLong(details.getOrDefault("fare", "0"));
                    town.visitorDistance += riders * distance;
                    town.fares += fare;
                    TownData origin = towns.get(subject);
                    String route = (origin == null ? subject : origin.name) + ">" + town.name;
                    visitsByRoute.merge(route, riders, Long::sum);
                    if (run.containsKey("minimum_fare_distance")) {
                        boolean payable = distance > 0 && distance >= parseDouble(run.get("minimum_fare_distance"));
                        if (riders < 1 || distance < 0 || fare < 0 || payable != (fare > 0)
                                || credit < 0 || credit > fare) {
                            invalidFares.add(route + " distance=" + distance + " riders=" + riders + " fare="
                                    + fare + " credit=" + credit + " @" + tick);
                        }
                    }
                    town.tourismMoney += credit;
                    town.moneyRunning += credit;
                    town.flow(CURRENCY, credit);
                }
                case ProductionEvent.PLAYER_TRADE -> {
                    Map<String, Double> delta = numbers(details.get("delta"), ',', ':');
                    delta.forEach(town::flow);
                    double money = delta.getOrDefault(CURRENCY, 0.0);
                    town.playerMoney += money;
                    town.moneyRunning += money;
                    // A player's sale is kept even past the cap, like any deposit.
                    delta.keySet().forEach(r -> town.allowOverCap(r, tick));
                }
                case ProductionEvent.RESEARCH_STARTED -> {
                    Map<String, Double> cost = numbers(details.get("cost"), ',', ':');
                    town.buys.add(new Buy(tick, subject, (int) parseLong(details.getOrDefault("level", "0")), cost,
                            details.getOrDefault("score", ""), details.getOrDefault("alt", ""),
                            details.getOrDefault("raises", ""), details.getOrDefault("binding", "")));
                    cost.forEach((k, v) -> town.flow(k, -v));
                    double money = cost.getOrDefault(CURRENCY, 0.0);
                    if (money != 0) {
                        town.researchMoney += money;
                        town.moneyRunning -= money;
                    }
                }
                default -> {
                    if (type.startsWith("contract_")) {
                        contract(town, type, subject, tick, details);
                    }
                }
            }
        }

        private void contract(TownData town, String type, String contractId, long tick, Map<String, String> d) {
            Auction a = auctions.computeIfAbsent(contractId, id -> {
                Auction created = new Auction();
                created.id = id;
                return created;
            });
            String resource = d.getOrDefault("resource", "");
            long quantity = parseLong(d.getOrDefault("quantity", "0"));
            String price = d.getOrDefault("price_per_unit", "");
            if (price.isEmpty() && !ProductionEvent.CONTRACT_COURIER_FEE_PAID.equals(type)) {
                nonFinite.add(town.name + " " + type + " " + contractId + " has no price");
            }
            double perUnit = parseDouble(price);
            double total = parseDouble(d.getOrDefault("price_total", ""));
            String counterpartId = d.getOrDefault("counterpart_id", "");
            switch (type) {
                case ProductionEvent.CONTRACT_LISTED -> {
                    a.resource = resource;
                    a.quantity = quantity;
                    a.seller = town.name;
                    a.asking = perUnit;
                    a.listedTick = tick;
                    // Goods of an auction that ends unsold go back to the seller even when it is full.
                    town.allowOverCap(resource, tick);
                }
                case ProductionEvent.CONTRACT_BID -> {
                    a.bids++;
                    // Losing bids are refunded, which may take money past the cap.
                    town.allowOverCap(CURRENCY, tick);
                }
                case ProductionEvent.CONTRACT_WON -> {
                    a.winner = town.name;
                    a.winningBid = perUnit;
                    a.wonTick = tick;
                    TownData seller = towns.get(counterpartId);
                    if (seller != null) {
                        // The goods leave the seller's escrow when the auction is won.
                        seller.flow(resource, -quantity);
                    }
                    if (!Double.isNaN(total)) {
                        town.contractSpent += total;
                        town.moneyRunning -= total;
                        town.flow(CURRENCY, -total);
                        if (seller != null) {
                            seller.contractIncome += total;
                            seller.moneyRunning += total;
                            seller.flow(CURRENCY, total);
                            seller.allowOverCap(CURRENCY, tick);
                        }
                    }
                }
                case ProductionEvent.CONTRACT_COURIER_DISPATCHED -> {
                    a.carrier = d.getOrDefault("counterpart", "");
                    a.dispatchedPrice = perUnit;
                }
                case ProductionEvent.CONTRACT_DELIVERED -> {
                    a.deliveredTick = tick;
                    a.deliveredPrice = perUnit;
                    a.end = "delivered";
                    town.flow(resource, quantity);
                    town.allowOverCap(resource, tick);
                }
                case ProductionEvent.CONTRACT_EXPIRED -> a.end = a.end.isEmpty() ? "expired" : a.end;
                case ProductionEvent.CONTRACT_CANCELLED -> a.end = a.end.isEmpty() ? "cancelled" : a.end;
                case ProductionEvent.CONTRACT_COURIER_FEE_PAID -> {
                    a.courierFee += quantity;
                    town.courierFees += quantity;
                    town.moneyRunning -= quantity;
                    town.flow(CURRENCY, -quantity);
                }
                default -> {
                }
            }
        }

        private static void endStall(TownData town, String recipe, long tick) {
            long[] start = town.openStallStart.remove(recipe);
            String reason = town.openStallReason.remove(recipe);
            if (start != null) {
                town.stallTicks.computeIfAbsent(recipe, r -> new TreeMap<>())
                        .merge(reason == null ? "" : reason, Math.max(0L, tick - start[0]), Long::sum);
            }
        }

        void closeOpenStalls() {
            for (TownData town : towns.values()) {
                for (String recipe : new ArrayList<>(town.openStallStart.keySet())) {
                    endStall(town, recipe, lastTick);
                }
            }
        }

        private Snap snap(long tick, Map<String, String> d, String stock) {
            Map<String, Integer> levels = new TreeMap<>();
            numbers(d.get("levels"), ',', ':').forEach((k, v) -> levels.put(k, v.intValue()));
            String ceiling = d.getOrDefault("food_ceiling", "");
            return new Snap(tick, parseLong(d.getOrDefault("pop", "0")), parseDouble(d.getOrDefault("pop_cap", "0")),
                    parseLong(d.getOrDefault("wu", "0")), parseLong(d.getOrDefault("wu_cap", "0")),
                    parseDouble(d.getOrDefault("happiness", "0")), (int) parseLong(d.getOrDefault("border", "0")),
                    "yes".equals(d.get("border_can_grow")), ceiling.isEmpty() ? null : parseDouble(ceiling),
                    d.getOrDefault("research", ""), levels, numbers(stock, ';', '='),
                    numbers(d.get("caps"), ',', ':'), numbers(d.get("escrow"), ',', ':'), d.getOrDefault("kit", ""),
                    numbers(d.get("buy_at"), ',', ':'), numbers(d.get("sell_at"), ',', ':'),
                    numbers(d.get("use_h"), ',', ':'), parseDouble(d.getOrDefault("wage", "0")),
                    parseLong(d.getOrDefault("tourists", "0")), parseLong(d.getOrDefault("tourist_cap", "0")),
                    numbers(d.get("prices"), ',', ':'));
        }

        // ---- checks ------------------------------------------------------------------------------

        List<Check> checks() {
            List<Check> checks = new ArrayList<>();
            if (run.containsKey("routes")) {
                Set<String> routes = new TreeSet<>();
                if (!run.get("routes").isEmpty()) {
                    routes.addAll(List.of(run.get("routes").split(",")));
                }
                List<String> violations = new ArrayList<>();
                for (String route : visitsByRoute.keySet()) {
                    if (!routes.contains(route)) violations.add("unexpected arrival " + route);
                }
                if ("live".equals(run.get("source"))) {
                    for (String route : routes) {
                        long count = visitsByRoute.getOrDefault(route, 0L);
                        if (count != 1) violations.add(route + " expected one ride, got " + count);
                    }
                }
                checks.add(Check.of("tourist_routes", violations, "visits match the scheduled routes"));
                checks.add(Check.of("tourist_fares", invalidFares, "fare thresholds and treasury credits respected"));
            }
            checks.add(Check.of("no_negative_stock", negativeStock, "no stock or stat went below 0"));
            List<String> overCap = new ArrayList<>();
            List<String> happiness = new ArrayList<>();
            List<String> pop = new ArrayList<>();
            List<String> wu = new ArrayList<>();
            for (TownData town : towns.values()) {
                for (Snap s : town.snaps) {
                    for (Map.Entry<String, Double> cap : s.caps().entrySet()) {
                        double held = s.stock().getOrDefault(cap.getKey(), 0.0);
                        Long allowedFrom = town.overCapAllowedFrom.get(cap.getKey());
                        if (held > cap.getValue() + 0.5 && (allowedFrom == null || allowedFrom > s.tick())) {
                            overCap.add(town.name + " " + cap.getKey() + " " + Detail.number(held) + "/"
                                    + Detail.number(cap.getValue()) + " @" + s.tick());
                        }
                    }
                    if (s.happiness() < 0 || s.happiness() > 100) {
                        happiness.add(town.name + " " + Detail.number(s.happiness()) + " @" + s.tick());
                    }
                    if (s.pop() > s.popCap() + 0.5) {
                        pop.add(town.name + " " + s.pop() + "/" + Detail.number(s.popCap()) + " @" + s.tick());
                    }
                    if (s.wu() > s.wuCap()) {
                        wu.add(town.name + " " + s.wu() + "/" + s.wuCap() + " @" + s.tick());
                    }
                }
            }
            checks.add(Check.of("stock_within_cap", overCap,
                    "nothing went over its cap except goods and money a contract brought in or returned"));
            checks.add(Check.of("happiness_in_range", happiness, "happiness stayed within 0 to 100"));
            checks.add(Check.of("population_within_cap", pop, "population never went over pop_cap"));
            checks.add(Check.of("work_units_within_cap", wu, "work units never went over wu_cap"));
            checks.add(Check.of("finite_numbers", nonFinite, "every number and contract price is finite"));
            List<String> prices = new ArrayList<>();
            for (Auction a : auctions.values()) {
                if (Double.isNaN(a.winningBid)) {
                    continue;
                }
                if (!Double.isNaN(a.dispatchedPrice) && !close(a.dispatchedPrice, a.winningBid)) {
                    prices.add(a.id + " won at " + Detail.number(a.winningBid) + ", dispatched at "
                            + Detail.number(a.dispatchedPrice));
                }
                if (!Double.isNaN(a.deliveredPrice) && !close(a.deliveredPrice, a.winningBid)) {
                    prices.add(a.id + " won at " + Detail.number(a.winningBid) + ", delivered at "
                            + Detail.number(a.deliveredPrice));
                }
            }
            checks.add(Check.of("contract_prices_agree", prices,
                    "dispatch and delivery rows carry the winning bid"));
            checks.add(Check.of("prices_within_limits", priceLimitBreaks,
                    "no town asked less than its own selling floor or bid more than its own limit"));
            List<String> underAsk = new ArrayList<>();
            for (Auction a : auctions.values()) {
                // Bids are whole emeralds, rounded up from the asking total
                if (!Double.isNaN(a.winningBid) && a.quantity > 0 && a.listedTick >= 0
                        && a.winningBid * a.quantity < a.asking * a.quantity - 1e-3) {
                    underAsk.add(a.id + " won at " + Detail.number(a.winningBid) + " a unit, asked "
                            + Detail.number(a.asking));
                }
            }
            checks.add(Check.of("winning_bids_meet_ask", underAsk, "every won auction paid at least its asking price"));
            checks.add(Check.of("stock_reconciles", stockMismatches(),
                    "every resource's held + escrowed stock changed by exactly what recipes, research, contracts"
                            + ", tourist rewards and player trades moved"));
            checks.add(Check.of("money_reconciles", moneyMismatches(),
                    "each town's money (held + escrowed) changed by exactly taxes - recipe inputs - research"
                            + " + sales - purchases - courier fees + tourist rewards + player trades"));
            return checks;
        }

        private static boolean close(double a, double b) {
            return Math.abs(a - b) <= 1.0e-3 * Math.max(1.0, Math.abs(b));
        }

        List<String> moneyMismatches() {
            List<String> out = new ArrayList<>();
            for (TownData town : towns.values()) {
                if (town.snaps.size() < 2) {
                    continue;
                }
                Snap first = town.snaps.get(0);
                Snap last = town.snaps.get(town.snaps.size() - 1);
                double actual = totalMoney(last) - totalMoney(first);
                // Flows between the first and last snapshot rows, in the order the file has them.
                double expected = town.moneyAtLastSnap - town.moneyAtFirstSnap;
                if (Math.abs(actual - expected) > MONEY_TOLERANCE) {
                    out.add(town.name + " changed by " + Detail.number(round(actual)) + ", flows add up to "
                            + Detail.number(round(expected)));
                }
            }
            return out;
        }

        /** Same as {@link #moneyMismatches()} for every resource. */
        List<String> stockMismatches() {
            List<String> out = new ArrayList<>();
            for (TownData town : towns.values()) {
                if (town.snaps.size() < 2 || town.flowAtFirstSnap == null) {
                    continue;
                }
                Snap first = town.snaps.get(0);
                Snap last = town.snaps.get(town.snaps.size() - 1);
                Set<String> resources = new TreeSet<>(first.caps().keySet());
                resources.addAll(last.caps().keySet());
                for (String r : resources) {
                    double actual = held(last, r) - held(first, r);
                    double expected = town.flowAtLastSnap.getOrDefault(r, 0.0)
                            - town.flowAtFirstSnap.getOrDefault(r, 0.0);
                    if (Math.abs(actual - expected) > STOCK_TOLERANCE) {
                        out.add(town.name + " " + r + " changed by " + Detail.number(round(actual))
                                + ", flows add up to " + Detail.number(round(expected)));
                    }
                }
            }
            return out;
        }

        static double held(Snap s, String resource) {
            return s.stock().getOrDefault(resource, 0.0) + s.escrow().getOrDefault(resource, 0.0);
        }

        private static double totalMoney(Snap s) {
            return s.stock().getOrDefault(CURRENCY, 0.0) + s.escrow().getOrDefault(CURRENCY, 0.0);
        }

        // ---- outputs -----------------------------------------------------------------------------

        String timeSeriesCsv() {
            Set<String> resources = new TreeSet<>();
            for (TownData town : towns.values()) {
                for (Snap s : town.snaps) {
                    resources.addAll(s.caps().keySet());
                }
            }
            List<String> header = new ArrayList<>(List.of("game_tick", "production_hours", "town", "kit", "pop",
                    "pop_cap", "food_ceiling", "happiness", "wu", "wu_cap", "border", "border_can_grow",
                    "research"));
            for (String r : resources) {
                header.add(r);
                header.add(r + "_cap");
                header.add(r + "_escrow");
            }
            StringBuilder out = new StringBuilder(Csv.row(header.toArray(String[]::new))).append('\n');
            for (TownData town : towns.values()) {
                for (Snap s : town.snaps) {
                    List<String> row = new ArrayList<>(List.of(Long.toString(s.tick()),
                            Detail.number(round(hours(s.tick()))), town.name, kit(town), Long.toString(s.pop()),
                            Detail.number(s.popCap()), s.foodCeiling() == null ? "" : Detail.number(s.foodCeiling()),
                            Detail.number(s.happiness()), Long.toString(s.wu()), Long.toString(s.wuCap()),
                            Integer.toString(s.border()), s.borderCanGrow() ? "yes" : "no", s.research()));
                    for (String r : resources) {
                        row.add(Detail.number(s.stock().getOrDefault(r, 0.0)));
                        row.add(Detail.number(s.caps().getOrDefault(r, 0.0)));
                        row.add(Detail.number(s.escrow().getOrDefault(r, 0.0)));
                    }
                    out.append(Csv.row(row.toArray(String[]::new))).append('\n');
                }
            }
            return out.toString();
        }

        String contractsCsv() {
            StringBuilder out = new StringBuilder(Csv.row("contract_id", "resource", "quantity", "seller",
                    "asking_per_unit", "listed_hour", "bids", "winner", "winning_bid_per_unit", "won_hour",
                    "carrier", "delivered_hour", "courier_fee", "outcome")).append('\n');
            for (Auction a : auctions.values()) {
                out.append(Csv.row(a.id, a.resource, Long.toString(a.quantity), a.seller, Detail.number(a.asking),
                        hourCell(a.listedTick), Integer.toString(a.bids), a.winner,
                        Double.isNaN(a.winningBid) ? "" : Detail.number(a.winningBid), hourCell(a.wonTick),
                        a.carrier, hourCell(a.deliveredTick), Long.toString(a.courierFee), outcome(a)))
                        .append('\n');
            }
            return out.toString();
        }

        private String hourCell(long tick) {
            return tick < 0 ? "" : Detail.number(round(hours(tick)));
        }

        private static String outcome(Auction a) {
            if (!a.end.isEmpty()) {
                return a.winner.isEmpty() && !"delivered".equals(a.end) ? "no_bids_" + a.end : a.end;
            }
            if (!a.winner.isEmpty()) {
                return "in_transit";
            }
            return "open";
        }

        String kit(TownData town) {
            for (int i = town.snaps.size() - 1; i >= 0; i--) {
                if (!town.snaps.get(i).kit().isEmpty()) {
                    return town.snaps.get(i).kit();
                }
            }
            return town.kit;
        }

        String markdown(Path events, List<Check> checks, long droppedShortStalls, long mergedWorkUnitChanges,
                Path series, Path contracts, List<String> warnings, Path viewer) {
            StringBuilder md = new StringBuilder("# Production report\n\n");
            md.append("Built from `").append(events.getFileName()).append("` (").append(rows).append(" rows). ")
                    .append("Time series: `").append(series.getFileName()).append("`. Auctions: `")
                    .append(contracts.getFileName()).append("`.");
            if (viewer != null) {
                md.append(" Charts: [`").append(viewer.getFileName()).append("`](").append(viewer.getFileName())
                        .append(") (open in a browser).");
            }
            md.append("\n\n");
            md.append("Production-hours are real hours of play at default settings (72,000 ticks at time scale 1).\n\n");
            md.append("## Run\n\n");
            md.append("| | |\n|---|---|\n");
            md.append("| Source | ").append(run.getOrDefault("source", "?")).append(" |\n");
            md.append("| Time scale | ").append(Detail.number(timeScale())).append(" |\n");
            md.append("| Ticks | ").append(lastTick).append(" |\n");
            md.append("| Production-hours | ").append(Detail.number(round(hours(lastTick)))).append(" |\n");
            md.append("| Towns | ").append(towns.size()).append(" |\n");
            md.append("| Town spacing | ").append(run.getOrDefault("spacing", "?")).append(" blocks |\n");
            for (Map.Entry<String, String> entry : run.entrySet()) {
                if (entry.getKey().contains(".")) {
                    md.append("| `").append(entry.getKey()).append("` | ").append(entry.getValue()).append(" |\n");
                }
            }
            md.append("| Short `output_full` stalls left out of the log | ").append(droppedShortStalls).append(" |\n");
            md.append("| `work_units_changed` folded into hourly rows | ").append(mergedWorkUnitChanges).append(" |\n");
            for (Map.Entry<String, Double> entry : runMetrics.entrySet()) {
                md.append("| ").append(entry.getKey()).append(" | ").append(Detail.number(round(entry.getValue())))
                        .append(" |\n");
            }
            md.append('\n');

            md.append("## Hard checks\n\n| Check | Result | Detail |\n|---|---|---|\n");
            for (Check check : checks) {
                md.append("| `").append(check.name()).append("` | ").append(check.passed() ? "pass" : "**FAIL**")
                        .append(" | ").append(cell(check.detail())).append(" |\n");
            }
            md.append('\n');

            ReportInsights.warningsSection(md, warnings);
            endState(md);
            population(md);
            ReportInsights.blockers(this, md);
            research(md);
            recipes(md);
            gates(md);
            money(md);
            contractsSection(md);
            ReportInsights.marketHealth(this, md);
            EconomyInsights.section(this, md);
            upgrades(md);
            survival(md);
            marketSection(md);
            knownAbsent(md);
            return md.toString();
        }

        private void endState(StringBuilder md) {
            md.append("## End state\n\n");
            Set<String> resources = resourcesSeen();
            md.append("| Town | Kit | Pop / cap | Food ceiling | Happiness | WU / cap | Border |");
            for (String r : resources) {
                md.append(' ').append(r).append(" |");
            }
            md.append("\n|---|---|---|---|---|---|---|");
            md.append("---|".repeat(resources.size())).append('\n');
            for (TownData town : towns.values()) {
                if (town.snaps.isEmpty()) {
                    continue;
                }
                Snap s = town.snaps.get(town.snaps.size() - 1);
                md.append("| ").append(town.name).append(" | ").append(kit(town)).append(" | ").append(s.pop())
                        .append(" / ").append(Detail.number(s.popCap())).append(" | ")
                        .append(s.foodCeiling() == null ? "-" : Detail.number(s.foodCeiling())).append(" | ")
                        .append(Detail.number(s.happiness())).append(" | ").append(s.wu()).append(" / ")
                        .append(s.wuCap()).append(" | ").append(s.border()).append(s.borderCanGrow() ? "" : " (blocked)")
                        .append(" |");
                for (String r : resources) {
                    md.append(' ').append(Detail.number(s.stock().getOrDefault(r, 0.0))).append(" / ")
                            .append(Detail.number(s.caps().getOrDefault(r, 0.0))).append(" |");
                }
                md.append('\n');
            }
            md.append('\n');
        }

        private Set<String> resourcesSeen() {
            Set<String> resources = new TreeSet<>();
            for (TownData town : towns.values()) {
                for (Snap s : town.snaps) {
                    resources.addAll(s.caps().keySet());
                }
            }
            return resources;
        }

        private void population(StringBuilder md) {
            md.append("## Population: food or cap?\n\n");
            md.append("Share of hourly snapshots in each state. *Food-limited*: population at ").append(pct(AT_CAP))
                    .append(" or more of the food ceiling (what food output can feed) but below ").append(pct(AT_CAP))
                    .append(" of pop_cap. *Cap-limited*: at ").append(pct(AT_CAP))
                    .append(" or more of pop_cap. The longest plateau is the longest stretch with no change.\n\n");
            md.append("| Town | Start pop | End pop | End pop_cap | End food ceiling | Food-limited | Cap-limited | Other | Longest plateau (h) |\n");
            md.append("|---|---|---|---|---|---|---|---|---|\n");
            for (TownData town : towns.values()) {
                if (town.snaps.isEmpty()) {
                    continue;
                }
                int food = 0;
                int cap = 0;
                long plateau = 0;
                long plateauStart = town.snaps.get(0).tick();
                long lastPop = town.snaps.get(0).pop();
                for (Snap s : town.snaps) {
                    if (s.pop() >= AT_CAP * s.popCap()) {
                        cap++;
                    } else if (s.foodCeiling() != null && s.pop() >= AT_CAP * s.foodCeiling()) {
                        food++;
                    }
                    if (s.pop() != lastPop) {
                        lastPop = s.pop();
                        plateauStart = s.tick();
                    }
                    plateau = Math.max(plateau, s.tick() - plateauStart);
                }
                int n = town.snaps.size();
                Snap first = town.snaps.get(0);
                Snap last = town.snaps.get(n - 1);
                md.append("| ").append(town.name).append(" | ").append(first.pop()).append(" | ").append(last.pop())
                        .append(" | ").append(Detail.number(last.popCap())).append(" | ")
                        .append(last.foodCeiling() == null ? "-" : Detail.number(last.foodCeiling())).append(" | ")
                        .append(pct((double) food / n)).append(" | ").append(pct((double) cap / n)).append(" | ")
                        .append(pct((double) (n - food - cap) / n)).append(" | ")
                        .append(Detail.number(round(hours(plateau)))).append(" |\n");
            }
            md.append('\n');
        }

        private void research(StringBuilder md) {
            md.append("## Research: useful or wasted?\n\n");
            md.append("A purchase is *wasted* when none of the limits it raises was holding the town back when it ")
                    .append("was chosen, before its cost was paid, by the same rules the research AI uses (`LimitCheck`): ")
                    .append("pop_cap below 80% full, no recipe waiting for work units, no stored resource at 90% of its cap, ")
                    .append("border growth blocked, or an unlock of a recipe that already runs.\n\n");
            md.append("| Town | Bought | Wasted | Wasted share | Spent (all) | Spent on wasted | Wood spent / wood made |\n");
            md.append("|---|---|---|---|---|---|---|\n");
            Map<String, long[]> byNode = new TreeMap<>();
            for (TownData town : towns.values()) {
                int wasted = 0;
                Map<String, Double> spent = new TreeMap<>();
                Map<String, Double> wastedSpent = new TreeMap<>();
                for (Buy buy : town.buys) {
                    boolean waste = "no".equals(buy.binding());
                    buy.cost().forEach((k, v) -> spent.merge(k, v, Double::sum));
                    if (waste) {
                        wasted++;
                        buy.cost().forEach((k, v) -> wastedSpent.merge(k, v, Double::sum));
                    }
                    long[] counts = byNode.computeIfAbsent(buy.node(), k -> new long[2]);
                    counts[0]++;
                    if (waste) {
                        counts[1]++;
                    }
                }
                double woodMade = town.produced.getOrDefault("wood", 0.0);
                double woodSpent = spent.getOrDefault("wood", 0.0);
                md.append("| ").append(town.name).append(" | ").append(town.buys.size()).append(" | ").append(wasted)
                        .append(" | ").append(town.buys.isEmpty() ? "-" : pct((double) wasted / town.buys.size()))
                        .append(" | ").append(amounts(spent)).append(" | ").append(amounts(wastedSpent)).append(" | ")
                        .append(woodMade > 0 ? pct(woodSpent / woodMade) : (woodSpent > 0 ? "no wood made" : "-"))
                        .append(" |\n");
            }
            md.append("\n| Node | Bought (all towns) | Wasted |\n|---|---|---|\n");
            for (Map.Entry<String, long[]> entry : byNode.entrySet()) {
                md.append("| ").append(entry.getKey()).append(" | ").append(entry.getValue()[0]).append(" | ")
                        .append(entry.getValue()[1]).append(" |\n");
            }
            md.append("\n### Timeline (first ").append(TIMELINE_MAX).append(" purchases per town)\n\n");
            md.append("`node level @hour [score; next best; binding]`\n\n");
            for (TownData town : towns.values()) {
                md.append("- **").append(town.name).append("**: ");
                if (town.buys.isEmpty()) {
                    md.append("nothing");
                }
                for (int i = 0; i < Math.min(TIMELINE_MAX, town.buys.size()); i++) {
                    Buy buy = town.buys.get(i);
                    if (i > 0) {
                        md.append(", ");
                    }
                    md.append(buy.node()).append(' ').append(buy.level()).append(" @")
                            .append(Detail.number(round(hours(buy.tick())))).append(" [").append(buy.score())
                            .append("; ").append(buy.alt().isEmpty() ? "-" : buy.alt()).append("; ")
                            .append(buy.binding().isEmpty() ? "-" : buy.binding()).append(']');
                }
                if (town.buys.size() > TIMELINE_MAX) {
                    md.append(", ... ").append(town.buys.size() - TIMELINE_MAX).append(" more");
                }
                md.append('\n');
            }
            md.append('\n');
        }

        private void recipes(StringBuilder md) {
            md.append("## Recipes\n\n");
            Set<String> recipes = new TreeSet<>();
            for (TownData town : towns.values()) {
                recipes.addAll(town.completions.keySet());
                recipes.addAll(town.stallTicks.keySet());
            }
            md.append("Completed cycles per town.\n\n| Town |");
            for (String r : recipes) {
                md.append(' ').append(r).append(" |");
            }
            md.append("\n|---|").append("---|".repeat(recipes.size())).append('\n');
            for (TownData town : towns.values()) {
                md.append("| ").append(town.name).append(" |");
                for (String r : recipes) {
                    md.append(' ').append(town.completions.getOrDefault(r, 0L)).append(" |");
                }
                md.append('\n');
            }
            md.append("\nShare of the run each recipe spent stalled, by reason (short `output_full` stalls are not "
                    + "in the log, so those shares are lower bounds).\n\n");
            md.append("| Town | Recipe | Stalled | Reasons |\n|---|---|---|---|\n");
            long span = Math.max(1L, lastTick - Math.min(firstTick, lastTick));
            for (TownData town : towns.values()) {
                for (Map.Entry<String, Map<String, Long>> recipe : town.stallTicks.entrySet()) {
                    long total = recipe.getValue().values().stream().mapToLong(Long::longValue).sum();
                    if (total * 100 < span) {
                        continue;
                    }
                    StringBuilder reasons = new StringBuilder();
                    for (Map.Entry<String, Long> reason : recipe.getValue().entrySet()) {
                        if (reasons.length() > 0) {
                            reasons.append(", ");
                        }
                        reasons.append(reason.getKey()).append(' ').append(pct((double) reason.getValue() / span));
                    }
                    md.append("| ").append(town.name).append(" | ").append(recipe.getKey()).append(" | ")
                            .append(pct((double) total / span)).append(" | ").append(reasons).append(" |\n");
                }
            }
            md.append('\n');
            md.append("Produced and consumed over the run.\n\n| Town | Produced | Consumed |\n|---|---|---|\n");
            for (TownData town : towns.values()) {
                md.append("| ").append(town.name).append(" | ").append(amounts(town.produced)).append(" | ")
                        .append(amounts(town.consumed)).append(" |\n");
            }
            md.append('\n');
        }

        /**
         * Recipes gated on stock: a share of the cap ({@code wood>20%}) or hours of reserve ({@code
         * reserve:wood>24h}). For each: the bar at the end of the run, the stock, how often the stock was over
         * the bar, and the cycles run. Read from the loaded {@code productions.csv}.
         */
        private void gates(StringBuilder md) {
            List<String[]> gates = new ArrayList<>();
            for (com.quackers29.businesscraft.production.ProductionRecipe recipe
                    : com.quackers29.businesscraft.production.ProductionRegistry.getAll()) {
                for (com.quackers29.businesscraft.data.parsers.Condition condition : allConditions(recipe)) {
                    String value = condition.getValue();
                    if (!condition.getOperator().startsWith(">")) {
                        continue;
                    }
                    if (condition.isReserve()) {
                        gates.add(new String[] {recipe.getId(), condition.reserveResource(),
                                value.substring(0, value.length() - 1), "h"});
                    } else if (condition.isPercentage() && value.endsWith("%")
                            && !Double.isNaN(parseDouble(value.substring(0, value.length() - 1)))) {
                        gates.add(new String[] {recipe.getId(), condition.getTarget(),
                                value.substring(0, value.length() - 1), "%"});
                    }
                }
            }
            if (gates.isEmpty()) {
                return;
            }
            md.append("## Stock gates\n\n");
            md.append("Recipes that only run while a stock is above a bar: a share of its cap (`%`) or hours of ")
                    .append("reserve at the town's use (`h`).\n\n");
            md.append("| Recipe | Gate | Town | Bar at end | Stock at end | Snapshots over the bar | Cycles run |\n");
            md.append("|---|---|---|---|---|---|---|\n");
            for (String[] gate : gates) {
                for (TownData town : towns.values()) {
                    if (town.snaps.isEmpty()) {
                        continue;
                    }
                    int over = 0;
                    for (Snap s : town.snaps) {
                        if (s.stock().getOrDefault(gate[1], 0.0) > bar(gate, s)) {
                            over++;
                        }
                    }
                    Snap last = town.snaps.get(town.snaps.size() - 1);
                    md.append("| ").append(gate[0]).append(" | ").append(gate[1]).append(" > ").append(gate[2])
                            .append(gate[3]).append(" | ").append(town.name).append(" | ")
                            .append(Detail.number(round(bar(gate, last)))).append(" | ")
                            .append(Detail.number(last.stock().getOrDefault(gate[1], 0.0))).append(" | ")
                            .append(pct((double) over / town.snaps.size())).append(" | ")
                            .append(town.completions.getOrDefault(gate[0], 0L)).append(" |\n");
                }
            }
            md.append('\n');
        }

        /** Stock a gate needs in a snapshot: a share of the cap, or hours of reserve at its use. */
        private static double bar(String[] gate, Snap s) {
            double amount = parseDouble(gate[2]);
            if ("h".equals(gate[3])) {
                return amount * s.usePerHour().getOrDefault(gate[1], 0.0);
            }
            return amount / 100.0 * s.caps().getOrDefault(gate[1], 0.0);
        }

        /** A recipe's conditions with each either-or condition opened into its alternatives. */
        private static List<com.quackers29.businesscraft.data.parsers.Condition> allConditions(
                com.quackers29.businesscraft.production.ProductionRecipe recipe) {
            List<com.quackers29.businesscraft.data.parsers.Condition> out = new ArrayList<>();
            for (com.quackers29.businesscraft.data.parsers.Condition condition : recipe.getConditions()) {
                if (condition.isAnyOf()) {
                    out.addAll(condition.getAlternatives());
                } else {
                    out.add(condition);
                }
            }
            return out;
        }

        private void money(StringBuilder md) {
            md.append("## Money\n\n");
            md.append("| Town | Start | End (held + escrow) | Cap | Taxes | Recipe inputs | Research | Sales | Purchases | Courier fees | Player trades | Tourism | At cap | Peak over cap |\n");
            md.append("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|\n");
            for (TownData town : towns.values()) {
                if (town.snaps.isEmpty()) {
                    continue;
                }
                Snap first = town.snaps.get(0);
                Snap last = town.snaps.get(town.snaps.size() - 1);
                int atCap = 0;
                double peakOver = 0;
                for (Snap s : town.snaps) {
                    double cap = s.caps().getOrDefault(CURRENCY, 0.0);
                    double held = s.stock().getOrDefault(CURRENCY, 0.0);
                    if (cap > 0 && held >= AT_CAP * cap) {
                        atCap++;
                    }
                    peakOver = Math.max(peakOver, held - cap);
                }
                md.append("| ").append(town.name).append(" | ").append(Detail.number(totalMoney(first))).append(" | ")
                        .append(Detail.number(totalMoney(last))).append(" | ")
                        .append(Detail.number(last.caps().getOrDefault(CURRENCY, 0.0))).append(" | ")
                        .append(Detail.number(round(town.taxes))).append(" | ")
                        .append(Detail.number(round(town.recipeMoneySpent))).append(" | ")
                        .append(Detail.number(round(town.researchMoney))).append(" | ")
                        .append(Detail.number(round(town.contractIncome))).append(" | ")
                        .append(Detail.number(round(town.contractSpent))).append(" | ")
                        .append(Detail.number(round(town.courierFees))).append(" | ")
                        .append(Detail.number(round(town.playerMoney))).append(" | ")
                        .append(Detail.number(round(town.tourismMoney))).append(" | ")
                        .append(pct((double) atCap / town.snaps.size())).append(" | ")
                        .append(peakOver > 0 ? Detail.number(round(peakOver)) : "-").append(" |\n");
            }
            md.append('\n');
        }

        private void contractsSection(StringBuilder md) {
            md.append("## Contracts\n\n");
            Map<String, long[]> byResource = new TreeMap<>();
            Map<String, double[]> prices = new TreeMap<>();
            Map<String, Integer> outcomes = new TreeMap<>();
            for (Auction a : auctions.values()) {
                outcomes.merge(outcome(a), 1, Integer::sum);
                long[] c = byResource.computeIfAbsent(a.resource, k -> new long[4]);
                c[0]++;
                if (!a.winner.isEmpty()) {
                    c[1]++;
                    double[] p = prices.computeIfAbsent(a.resource, k -> new double[3]);
                    p[0] += a.asking;
                    p[1] += a.winningBid;
                    p[2]++;
                }
                if (a.bids == 0) {
                    c[2]++;
                }
                c[3] += a.quantity;
            }
            md.append("Outcomes: ");
            if (outcomes.isEmpty()) {
                md.append("no auctions");
            }
            boolean first = true;
            for (Map.Entry<String, Integer> entry : outcomes.entrySet()) {
                md.append(first ? "" : ", ").append(entry.getKey()).append(' ').append(entry.getValue());
                first = false;
            }
            md.append(".\n\n| Resource | Listed | Units listed | Won | No bids | Avg asking / unit | Avg winning bid / unit |\n");
            md.append("|---|---|---|---|---|---|---|\n");
            for (Map.Entry<String, long[]> entry : byResource.entrySet()) {
                double[] p = prices.get(entry.getKey());
                md.append("| ").append(entry.getKey()).append(" | ").append(entry.getValue()[0]).append(" | ")
                        .append(entry.getValue()[3]).append(" | ").append(entry.getValue()[1]).append(" | ")
                        .append(entry.getValue()[2]).append(" | ")
                        .append(p == null ? "-" : Detail.number(round(p[0] / p[2]))).append(" | ")
                        .append(p == null ? "-" : Detail.number(round(p[1] / p[2]))).append(" |\n");
            }
            md.append("\nWho sold to whom (won auctions).\n\n| Seller | Buyer | Resource | Auctions | Units |\n|---|---|---|---|---|\n");
            Map<String, long[]> flows = new TreeMap<>();
            for (Auction a : auctions.values()) {
                if (!a.winner.isEmpty()) {
                    long[] f = flows.computeIfAbsent(a.seller + "|" + a.winner + "|" + a.resource, k -> new long[2]);
                    f[0]++;
                    f[1] += a.quantity;
                }
            }
            for (Map.Entry<String, long[]> entry : flows.entrySet()) {
                String[] parts = entry.getKey().split("\\|", -1);
                md.append("| ").append(parts[0]).append(" | ").append(parts[1]).append(" | ").append(parts[2])
                        .append(" | ").append(entry.getValue()[0]).append(" | ").append(entry.getValue()[1]).append(" |\n");
            }
            md.append('\n');
        }

        private void upgrades(StringBuilder md) {
            md.append("## Upgrade levels at the end\n\n");
            Set<String> nodes = new TreeSet<>();
            for (TownData town : towns.values()) {
                if (!town.snaps.isEmpty()) {
                    nodes.addAll(town.snaps.get(town.snaps.size() - 1).levels().keySet());
                }
            }
            md.append("| Node |");
            for (TownData town : towns.values()) {
                md.append(' ').append(town.name).append(" |");
            }
            md.append("\n|---|").append("---|".repeat(towns.size())).append('\n');
            for (String node : nodes) {
                md.append("| ").append(node).append(" |");
                for (TownData town : towns.values()) {
                    Integer level = town.snaps.isEmpty() ? null
                            : town.snaps.get(town.snaps.size() - 1).levels().get(node);
                    md.append(' ').append(level == null ? "-" : level.toString()).append(" |");
                }
                md.append('\n');
            }
            md.append('\n');
        }

        private void survival(StringBuilder md) {
            md.append("## Survival\n\n");
            md.append("Time each town spent at its lowest population of the run while that was 5 or less, ")
                    .append("and whether it recovered.\n\n");
            boolean any = false;
            for (TownData town : towns.values()) {
                if (town.snaps.isEmpty()) {
                    continue;
                }
                long min = Long.MAX_VALUE;
                for (Snap s : town.snaps) {
                    min = Math.min(min, s.pop());
                }
                if (min > 5) {
                    continue;
                }
                long atFloor = 0;
                long previous = -1;
                for (Snap s : town.snaps) {
                    if (s.pop() == min && previous >= 0) {
                        atFloor += s.tick() - previous;
                    }
                    previous = s.tick();
                }
                Snap last = town.snaps.get(town.snaps.size() - 1);
                any = true;
                md.append("- ").append(town.name).append(": ").append(Detail.number(round(hours(atFloor))))
                        .append(" h at ").append(min).append(last.pop() > min ? ", recovered to " + last.pop()
                                : ", still there at the end").append('\n');
            }
            if (!any) {
                md.append("No town fell to 5 people or fewer.\n");
            }
            md.append('\n');
        }

        private void marketSection(StringBuilder md) {
            md.append("## Market prices\n\n");
            if (market.isEmpty()) {
                md.append("No market rows.\n\n");
                return;
            }
            @SuppressWarnings("unchecked")
            Map<String, String> firstPrices = (Map<String, String>) market.get(0)[1];
            Set<String> resources = new TreeSet<>(firstPrices.keySet());
            int step = Math.max(1, market.size() / 10);
            md.append("| Production-hour |");
            for (String r : resources) {
                md.append(' ').append(r).append(" |");
            }
            md.append("\n|---|").append("---|".repeat(resources.size())).append('\n');
            for (int i = 0; i < market.size(); i += step) {
                appendMarketRow(md, i, resources);
            }
            if ((market.size() - 1) % step != 0) {
                appendMarketRow(md, market.size() - 1, resources);
            }
            md.append('\n');
        }

        @SuppressWarnings("unchecked")
        private void appendMarketRow(StringBuilder md, int index, Set<String> resources) {
            long tick = (Long) market.get(index)[0];
            Map<String, String> prices = (Map<String, String>) market.get(index)[1];
            md.append("| ").append(Detail.number(round(hours(tick)))).append(" |");
            for (String r : resources) {
                md.append(' ').append(prices.getOrDefault(r, "")).append(" |");
            }
            md.append('\n');
        }

        private void knownAbsent(StringBuilder md) {
            md.append("## Expected in a world with no players\n\n");
            Set<String> neverMade = new LinkedHashSet<>(resourcesSeen());
            for (TownData town : towns.values()) {
                neverMade.removeAll(town.produced.keySet());
                for (Auction a : auctions.values()) {
                    if (!a.winner.isEmpty()) {
                        neverMade.remove(a.resource);
                    }
                }
            }
            md.append("- Never produced or traded: ").append(neverMade.isEmpty() ? "none" : String.join(", ", neverMade))
                    .append(".\n");
            long couriers = auctions.values().stream()
                    .filter(a -> !a.carrier.isEmpty() && !"snail_mail".equals(a.carrier)).count();
            md.append("- Auctions carried by a player courier: ").append(couriers)
                    .append(". With no players every won auction goes by snail mail.\n");
            md.append("- Recorded tourist arrivals: ").append(towns.values().stream().mapToLong(t -> t.arrivals).sum())
                    .append("\n\n");
        }
    }

    // ---- helpers ---------------------------------------------------------------------------------

    static Map<String, Double> numbers(String packed, char pairSep, char keySep) {
        Map<String, Double> out = new TreeMap<>();
        if (packed == null || packed.isEmpty()) {
            return out;
        }
        for (String part : packed.split(java.util.regex.Pattern.quote(String.valueOf(pairSep)))) {
            int at = part.indexOf(keySep);
            if (at <= 0) {
                continue;
            }
            try {
                out.put(part.substring(0, at), Double.parseDouble(part.substring(at + 1)));
            } catch (NumberFormatException ignored) {
                // A non-numeric value (a name) is not a stock amount.
            }
        }
        return out;
    }

    private static long parseLong(String value) {
        try {
            return value == null || value.isEmpty() ? 0L : (long) Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static double parseDouble(String value) {
        try {
            return value == null || value.isEmpty() ? Double.NaN : Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static String pct(double share) {
        return String.format(Locale.ROOT, "%.0f%%", share * 100.0);
    }

    private static String amounts(Map<String, Double> values) {
        if (values.isEmpty()) {
            return "-";
        }
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Double> entry : values.entrySet()) {
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append(entry.getKey()).append(' ').append(Detail.number(round(entry.getValue())));
        }
        return out.toString();
    }

    private static String cell(String text) {
        return text.replace("|", "\\|");
    }
}
