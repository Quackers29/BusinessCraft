package com.quackers29.businesscraft.client.showcase;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.quackers29.businesscraft.client.showcase.ShowcaseProductionLayout.TOWNS;

/** A single source of town positions and directed connections for both lab and dedicated server. */
public record ProductionRailPlan(int spacing, boolean clustered, Network network) {
    public static final String PROPERTY = "businesscraft.showcase.railPlan";
    public static final int STOP_OFFSET = 7;

    public enum Network {
        NONE, LOCAL, HUB, DIRECT, CHAIN, ISLANDS, BYPASS, COLUMNS;

        public boolean physical() {
            return switch (this) {
                case CHAIN, ISLANDS, BYPASS, COLUMNS -> true;
                default -> false;
            };
        }
    }

    public record Link(int from, int to) {}

    public ProductionRailPlan {
        if (spacing < 2 * ShowcaseProductionLayout.BORDER_RADIUS || spacing > 99999 || network == null) {
            throw new IllegalArgumentException("Invalid network or spacing " + spacing);
        }
    }

    public static ProductionRailPlan parse(String raw) {
        if (!raw.matches("[0-9]{2,5}c?-[a-z]+")) {
            throw new IllegalArgumentException("Expected spacing[c]-network, got " + raw);
        }
        String[] parts = raw.split("-");
        int spacing = Integer.parseInt(parts[0].replace("c", ""));
        return new ProductionRailPlan(spacing, parts[0].endsWith("c"),
                Network.valueOf(parts[1].toUpperCase(Locale.ROOT)));
    }

    /** Keep chunk loading and the longest ride within the live smoke test's budget. */
    public static ProductionRailPlan live(String raw) {
        ProductionRailPlan plan = parse(raw);
        if (!plan.network.physical() || plan.spacing < 26 || plan.spacing > 300
                || plan.links().stream().anyMatch(link -> plan.length(link) > 600)) {
            throw new IllegalArgumentException("Use chain, columns, islands or bypass with spacing 26..300 "
                    + "and no physical link longer than 600 blocks");
        }
        return plan;
    }

    @Override public String toString() {
        return spacing + (clustered ? "c-" : "-") + network.name().toLowerCase(Locale.ROOT);
    }

    private static boolean west(int i) {
        return TOWNS.get(i).column() < 2;
    }

    public int x(int i) {
        return TOWNS.get(i).dx(spacing) + (clustered && !west(i) ? 10 * spacing : 0);
    }

    public int z(int i) {
        return TOWNS.get(i).dz(spacing);
    }

    public int length(Link link) {
        return Math.abs(x(link.from) - x(link.to)) + Math.abs(z(link.from) - z(link.to));
    }

    /** Include the actual routes and thresholds in the log so replay needs no installed config. */
    public void describe(java.util.Map<String, String> run) {
        run.put("network", network.name());
        run.put("clustered", Boolean.toString(clustered));
        run.put("routes", links().stream().map(link -> TOWNS.get(link.from).name() + ">" + TOWNS.get(link.to).name())
                .collect(java.util.stream.Collectors.joining(",")));
        run.put("minimum_fare_distance", Integer.toString(
                com.quackers29.businesscraft.config.EconomyConfig.get().minPayoutDistance));
    }

    public List<Link> links() {
        List<Link> result = new ArrayList<>();
        for (int i = 0; i < TOWNS.size(); i++) {
            for (int j = 0; j < TOWNS.size(); j++) {
                if (i == j) continue;
                boolean connect = switch (network) {
                    case NONE -> false;
                    case DIRECT -> true;
                    case LOCAL -> west(i) == west(j);
                    case HUB -> i == 0 || j == 0;
                    case CHAIN -> nextStop(i, j);
                    case ISLANDS -> west(i) == west(j) && nextStop(i, j);
                    case BYPASS -> TOWNS.get(j).column() < 3 && TOWNS.get(i).column() < 3 && nextStop(i, j);
                    case COLUMNS -> TOWNS.get(i).column() == TOWNS.get(j).column()
                            && TOWNS.get(j).row() == TOWNS.get(i).row() + 1;
                };
                if (connect) result.add(new Link(i, j));
            }
        }
        return List.copyOf(result);
    }

    /** Traverse alternate columns north and south. Each station has at most one outgoing train. */
    private static boolean nextStop(int from, int to) {
        var a = TOWNS.get(from);
        var b = TOWNS.get(to);
        int step = a.column() % 2 == 0 ? 1 : -1;
        if (a.column() == b.column()) return b.row() == a.row() + step;
        return b.column() == a.column() + 1 && b.row() == a.row()
                && TOWNS.stream().noneMatch(t -> t.column() == a.column() && t.row() == a.row() + step);
    }
}
