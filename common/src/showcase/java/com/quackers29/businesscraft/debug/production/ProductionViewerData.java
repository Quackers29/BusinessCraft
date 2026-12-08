package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The data behind {@code production-viewer-*.html}: one JSON document built from a read event log. Everything
 * in it is discovered from the log (towns, resources, stats, run settings), so any run, profile or config
 * gives a working viewer.
 *
 * <p>Layout: one shared axis ({@code ticks}, {@code hours} in production hours) for the town snapshot
 * rounds; per town a map of series aligned to it; global prices on their own axis. A series is encoded as
 * {@code {"c":v}} (one value throughout), {@code {"r":[v,n,v,n,...]}} (runs of equal values) or
 * {@code {"v":[...]}} (plain), whichever is shortest; {@code null} marks rounds the town did not report.
 * Numbers keep 4 significant digits.
 */
final class ProductionViewerData {
    static final int VERSION = 1;
    static final int DIGITS = 4;
    private static final Set<String> NOT_RESOURCES = Set.of("pop", "wu", "border");
    private static final Pattern AT_TICK = Pattern.compile("@(\\d+)");

    /** Stat id, label, unit, getter: the numeric fields of a snapshot shown as town stats. */
    private record Stat(String id, String label, String unit, Function<ProductionReport.Snap, Double> value) {
    }

    private static final List<Stat> STATS = List.of(
            new Stat("pop", "Population", "", s -> (double) s.pop()),
            new Stat("pop_cap", "Population cap", "", ProductionReport.Snap::popCap),
            new Stat("food_ceiling", "Food ceiling", "", ProductionReport.Snap::foodCeiling),
            new Stat("happiness", "Happiness", "%", ProductionReport.Snap::happiness),
            new Stat("wu", "Work units", "WU", s -> (double) s.wu()),
            new Stat("wu_cap", "Work unit cap", "WU", s -> (double) s.wuCap()),
            new Stat("wage", "Shadow wage", "em/WU", ProductionReport.Snap::wage),
            new Stat("border", "Border radius", "m", s -> (double) s.border()),
            new Stat("tourists", "Tourists", "", s -> (double) s.tourists()),
            new Stat("tourist_cap", "Tourist cap", "", s -> (double) s.touristCap()));

    /** Per-resource series kinds: key prefix, label, the snapshot map they come from. */
    private record Kind(String id, String label, Function<ProductionReport.Snap, Map<String, Double>> values) {
    }

    private static final List<Kind> KINDS = List.of(
            new Kind("stock", "Stock", ProductionReport.Snap::stock),
            new Kind("cap", "Cap", ProductionReport.Snap::caps),
            new Kind("buyAt", "Buy target", ProductionReport.Snap::buyAt),
            new Kind("sellAt", "Sell target", ProductionReport.Snap::sellAt),
            new Kind("escrow", "Escrow", ProductionReport.Snap::escrow),
            new Kind("use", "Use per hour", ProductionReport.Snap::usePerHour),
            new Kind("price", "Town price", ProductionReport.Snap::prices));

    private ProductionViewerData() {
    }

    static String json(ProductionReport.Analysis analysis) {
        ProductionReport.Model model = analysis.model();
        Json out = new Json();
        out.open('{');
        out.key("version").num(VERSION);
        meta(out, model);
        checks(out, analysis);

        // ---- shared axis: every tick any town reported a snapshot
        TreeSet<Long> tickSet = new TreeSet<>();
        for (ProductionReport.TownData town : model.towns.values()) {
            town.snaps.forEach(s -> tickSet.add(s.tick()));
        }
        long[] ticks = tickSet.stream().mapToLong(Long::longValue).toArray();
        out.key("ticks").longs(ticks);
        out.key("hours").open('[');
        for (long tick : ticks) {
            out.item().num(model.hours(tick));
        }
        out.close(']');

        List<ProductionReport.TownData> towns = model.towns.values().stream().filter(t -> !t.snaps.isEmpty()).toList();
        TreeSet<String> resourceIds = new TreeSet<>();
        for (ProductionReport.TownData town : towns) {
            for (ProductionReport.Snap snap : town.snaps) {
                snap.caps().keySet().forEach(resourceIds::add);
                snap.stock().keySet().forEach(resourceIds::add);
            }
        }
        for (Object[] row : model.market) {
            @SuppressWarnings("unchecked")
            Map<String, String> prices = (Map<String, String>) row[1];
            resourceIds.addAll(prices.keySet());
        }
        resourceIds.removeAll(NOT_RESOURCES);

        out.key("towns").open('[');
        for (ProductionReport.TownData town : towns) {
            out.item().open('{');
            out.key("id").str(town.id);
            out.key("name").str(town.name);
            out.key("biome").str(town.biome);
            String kit = town.kit;
            if (kit.isEmpty()) {
                kit = town.snaps.get(town.snaps.size() - 1).kit();
            }
            out.key("kit").str(kit);
            out.close('}');
        }
        out.close(']');

        out.key("resources").open('[');
        for (String id : resourceIds) {
            out.item().open('{').key("id").str(id).key("name").str(displayName(id)).close('}');
        }
        out.close(']');

        out.key("stats").open('[');
        for (Stat stat : STATS) {
            out.item().open('{').key("id").str(stat.id()).key("label").str(stat.label()).key("unit").str(stat.unit())
                    .close('}');
        }
        out.close(']');
        out.key("kinds").open('[');
        for (Kind kind : KINDS) {
            out.item().open('{').key("id").str(kind.id()).key("label").str(kind.label()).close('}');
        }
        out.close(']');

        // ---- town series
        out.key("series").open('[');
        for (ProductionReport.TownData town : towns) {
            Double[][] byStat = new Double[STATS.size()][ticks.length];
            Map<String, Double[]> byResource = new TreeMap<>();
            for (ProductionReport.Snap snap : town.snaps) {
                int at = Arrays.binarySearch(ticks, snap.tick());
                for (int i = 0; i < STATS.size(); i++) {
                    byStat[i][at] = STATS.get(i).value().apply(snap);
                }
                for (Kind kind : KINDS) {
                    Map<String, Double> values = kind.values().apply(snap);
                    for (String id : resourceIds) {
                        Double value = values.get(id);
                        if (value == null && (kind.id().equals("stock") || kind.id().equals("escrow")
                                || kind.id().equals("use"))) {
                            value = 0.0; // only non-zero entries are logged
                        }
                        if (value != null) {
                            byResource.computeIfAbsent(kind.id() + ":" + id, k -> new Double[ticks.length])[at] = value;
                        }
                    }
                }
            }
            out.item().open('{');
            for (int i = 0; i < STATS.size(); i++) {
                if (Arrays.stream(byStat[i]).anyMatch(v -> v != null && !v.isNaN())) {
                    out.key("stat:" + STATS.get(i).id()).series(byStat[i]);
                }
            }
            for (Map.Entry<String, Double[]> entry : byResource.entrySet()) {
                out.key(entry.getKey()).series(entry.getValue());
            }
            out.close('}');
        }
        out.close(']');

        global(out, model, resourceIds);
        auctions(out, model, ticks, resourceIds);
        markers(out, model, analysis, towns);
        recipes(out, towns);
        out.close('}');
        return out.toString();
    }

    private static void meta(Json out, ProductionReport.Model model) {
        out.key("meta").open('{');
        out.key("profile").str(model.run.getOrDefault("profile", ""));
        out.key("source").str(model.run.getOrDefault("source", ""));
        out.key("seed").str(model.run.getOrDefault("seed", ""));
        out.key("spacing").str(model.run.getOrDefault("spacing", ""));
        out.key("timeScale").num(model.timeScale());
        out.key("ticksPerHour").num(ProductionReport.TICKS_PER_PRODUCTION_HOUR / model.timeScale());
        out.key("hours").num(model.hours(model.lastTick));
        out.key("firstTick").num(model.firstTick == Long.MAX_VALUE ? 0 : model.firstTick);
        out.key("lastTick").num(model.lastTick);
        out.key("rows").num(model.rows);
        out.key("reloadAtHours").num(parse(model.run.get("reload_at_hours")));
        out.key("generatedAt").str(Instant.now().toString());
        out.key("run").open('{');
        model.run.forEach((k, v) -> out.key(k).str(v));
        out.close('}');
        out.close('}');
    }

    private static void checks(Json out, ProductionReport.Analysis analysis) {
        out.key("checks").open('[');
        for (ProductionReport.Check check : analysis.checks()) {
            out.item().open('{').key("name").str(check.name()).key("passed").bool(check.passed())
                    .key("detail").str(check.detail()).close('}');
        }
        out.close(']');
        out.key("warnings").open('[');
        analysis.warnings().forEach(w -> out.item().str(w));
        out.close(']');
        out.key("metrics").open('{');
        new TreeMap<>(analysis.metrics()).forEach((k, v) -> out.key(k).num(v));
        out.close('}');
    }

    private static void global(Json out, ProductionReport.Model model, Set<String> resourceIds) {
        TreeMap<Long, Map<String, String>> byTick = new TreeMap<>();
        for (Object[] row : model.market) {
            @SuppressWarnings("unchecked")
            Map<String, String> prices = (Map<String, String>) row[1];
            byTick.put((Long) row[0], prices);
        }
        long[] ticks = byTick.keySet().stream().mapToLong(Long::longValue).toArray();
        out.key("global").open('{');
        out.key("ticks").longs(ticks);
        out.key("hours").open('[');
        for (long tick : ticks) {
            out.item().num(model.hours(tick));
        }
        out.close(']');
        out.key("series").open('{');
        for (String id : resourceIds) {
            Double[] values = new Double[ticks.length];
            int i = 0;
            boolean any = false;
            for (Map<String, String> prices : byTick.values()) {
                String text = prices.get(id);
                if (text != null) {
                    values[i] = parse(text);
                    any = true;
                }
                i++;
            }
            if (any) {
                out.key("price:" + id).series(values);
            }
        }
        out.close('}');
        out.close('}');
    }

    /** Auctions per snapshot interval and resource: listed, won, unsold, and the mean winning price per unit. */
    private static void auctions(Json out, ProductionReport.Model model, long[] ticks, Set<String> resourceIds) {
        Map<String, double[][]> byResource = new TreeMap<>();
        for (ProductionReport.Auction a : model.auctions.values()) {
            if (a.resource.isEmpty() || ticks.length == 0) {
                continue;
            }
            double[][] rows = byResource.computeIfAbsent(a.resource, k -> new double[5][ticks.length]);
            if (a.listedTick >= 0) {
                rows[0][bucket(ticks, a.listedTick)]++;
                if (a.end.equals("expired") && a.winner.isEmpty()) {
                    rows[2][bucket(ticks, a.listedTick)]++;
                }
            }
            if (a.wonTick >= 0) {
                int at = bucket(ticks, a.wonTick);
                rows[1][at]++;
                if (!Double.isNaN(a.winningBid)) {
                    rows[3][at] += a.winningBid;
                    rows[4][at]++;
                }
            }
        }
        out.key("auctions").open('{');
        for (Map.Entry<String, double[][]> entry : byResource.entrySet()) {
            double[][] rows = entry.getValue();
            Double[] mean = new Double[ticks.length];
            for (int i = 0; i < ticks.length; i++) {
                mean[i] = rows[4][i] > 0 ? rows[3][i] / rows[4][i] : null;
            }
            out.key(entry.getKey()).open('{');
            out.key("listed").series(boxed(rows[0]));
            out.key("won").series(boxed(rows[1]));
            out.key("unsold").series(boxed(rows[2]));
            out.key("price").series(mean);
            out.close('}');
        }
        out.close('}');
    }

    /** Index of the snapshot round an event falls before or at: events are counted in the round they lead up to. */
    static int bucket(long[] ticks, long tick) {
        int at = Arrays.binarySearch(ticks, tick);
        if (at < 0) {
            at = -at - 1;
        }
        return Math.min(at, ticks.length - 1);
    }

    private static void markers(Json out, ProductionReport.Model model, ProductionReport.Analysis analysis,
            List<ProductionReport.TownData> towns) {
        out.key("markers").open('[');
        for (int t = 0; t < towns.size(); t++) {
            for (ProductionReport.Buy buy : towns.get(t).buys) {
                out.item().open('{').key("hours").num(model.hours(buy.tick())).key("town").num(t)
                        .key("kind").str("research").key("label").str(buy.node() + " " + buy.level()).close('}');
            }
        }
        double reload = parse(model.run.get("reload_at_hours"));
        if (reload > 0) {
            out.item().open('{').key("hours").num(reload).key("town").num(-1).key("kind").str("reload")
                    .key("label").str("save and reload").close('}');
        }
        for (ProductionReport.Check check : analysis.checks()) {
            if (check.passed()) {
                continue;
            }
            Matcher matcher = AT_TICK.matcher(check.detail());
            while (matcher.find()) {
                out.item().open('{').key("hours").num(model.hours(Long.parseLong(matcher.group(1))))
                        .key("town").num(-1).key("kind").str("check").key("label").str(check.name()).close('}');
            }
        }
        out.close(']');
    }

    private static void recipes(Json out, List<ProductionReport.TownData> towns) {
        out.key("recipes").open('[');
        for (ProductionReport.TownData town : towns) {
            out.item().open('{');
            Set<String> names = new TreeSet<>(town.completions.keySet());
            names.addAll(town.stallTicks.keySet());
            for (String recipe : names) {
                long stalled = town.stallTicks.getOrDefault(recipe, Map.of()).values().stream()
                        .mapToLong(Long::longValue).sum();
                out.key(recipe).open('[').item().num(town.completions.getOrDefault(recipe, 0L)).item().num(stalled)
                        .close(']');
            }
            out.close('}');
        }
        out.close(']');
    }

    private static String displayName(String id) {
        try {
            ResourceType type = ResourceRegistry.get(id);
            if (type != null && type.getDisplayName() != null && !type.getDisplayName().isBlank()) {
                return type.getDisplayName();
            }
        } catch (RuntimeException ignored) {
            // registries not loaded (a log read on its own): fall back to the id
        }
        return id.isEmpty() ? id : Character.toUpperCase(id.charAt(0)) + id.substring(1).replace('_', ' ');
    }

    private static Double[] boxed(double[] values) {
        Double[] out = new Double[values.length];
        for (int i = 0; i < values.length; i++) {
            out[i] = values[i];
        }
        return out;
    }

    private static double parse(String text) {
        try {
            return text == null || text.isEmpty() ? 0 : Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** {@code value} with {@link #DIGITS} significant digits, no exponent, no trailing zeros. */
    static String number(double value) {
        if (!Double.isFinite(value)) {
            return "null";
        }
        if (value == Math.rint(value) && Math.abs(value) < 1.0e15) {
            return Long.toString((long) value);
        }
        double abs = Math.abs(value);
        int magnitude = (int) Math.floor(Math.log10(abs));
        int decimals = Math.max(0, DIGITS - 1 - magnitude);
        if (decimals > 12) {
            return "0"; // below 1e-9: noise
        }
        long scaled = Math.round(abs * Math.pow(10, decimals));
        String digits = Long.toString(scaled);
        StringBuilder text = new StringBuilder();
        if (value < 0 && scaled != 0) {
            text.append('-');
        }
        if (decimals == 0) {
            return text.append(digits).toString();
        }
        while (digits.length() <= decimals) {
            digits = "0" + digits;
        }
        String whole = digits.substring(0, digits.length() - decimals);
        String fraction = digits.substring(digits.length() - decimals).replaceAll("0+$", "");
        text.append(whole);
        if (!fraction.isEmpty()) {
            text.append('.').append(fraction);
        }
        return text.toString();
    }

    /** A minimal JSON writer: commas are placed by {@link #key} and {@link #item}. */
    static final class Json {
        private final StringBuilder out = new StringBuilder(1 << 20);
        private final List<Boolean> first = new ArrayList<>();

        Json open(char bracket) {
            out.append(bracket);
            first.add(true);
            return this;
        }

        Json close(char bracket) {
            first.remove(first.size() - 1);
            out.append(bracket);
            return this;
        }

        Json key(String key) {
            comma();
            string(key);
            out.append(':');
            return this;
        }

        Json item() {
            comma();
            return this;
        }

        Json str(String value) {
            string(value == null ? "" : value);
            return this;
        }

        Json num(double value) {
            out.append(number(value));
            return this;
        }

        Json bool(boolean value) {
            out.append(value);
            return this;
        }

        Json longs(long[] values) {
            out.append('[');
            for (int i = 0; i < values.length; i++) {
                if (i > 0) {
                    out.append(',');
                }
                out.append(values[i]);
            }
            out.append(']');
            return this;
        }

        /** A series as its shortest encoding: constant, runs or plain. */
        Json series(Double[] values) {
            String[] text = new String[values.length];
            for (int i = 0; i < values.length; i++) {
                text[i] = values[i] == null ? "null" : number(values[i]);
            }
            List<String> runs = new ArrayList<>();
            int plainLength = 0;
            for (int i = 0; i < text.length; ) {
                int j = i;
                while (j < text.length && text[j].equals(text[i])) {
                    j++;
                }
                runs.add(text[i]);
                runs.add(Integer.toString(j - i));
                plainLength += (text[i].length() + 1) * (j - i);
                i = j;
            }
            int runLength = runs.stream().mapToInt(s -> s.length() + 1).sum();
            if (runs.size() == 2) {
                out.append("{\"c\":").append(runs.get(0)).append('}');
            } else if (runLength < plainLength) {
                out.append("{\"r\":[").append(String.join(",", runs)).append("]}");
            } else {
                out.append("{\"v\":[").append(String.join(",", text)).append("]}");
            }
            return this;
        }

        private void comma() {
            int last = first.size() - 1;
            if (last >= 0) {
                if (!first.get(last)) {
                    out.append(',');
                }
                first.set(last, false);
            }
        }

        private void string(String value) {
            out.append('"');
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                switch (c) {
                    case '"' -> out.append("\\\"");
                    case '\\' -> out.append("\\\\");
                    case '\n' -> out.append("\\n");
                    case '\r' -> out.append("\\r");
                    case '\t' -> out.append("\\t");
                    case '<' -> out.append("\\u003c"); // never close the embedding <script>
                    default -> {
                        if (c < 0x20 || c == ' ' || c == ' ') {
                            out.append(String.format("\\u%04x", (int) c));
                        } else {
                            out.append(c);
                        }
                    }
                }
            }
            out.append('"');
        }

        @Override
        public String toString() {
            return out.toString();
        }
    }
}
