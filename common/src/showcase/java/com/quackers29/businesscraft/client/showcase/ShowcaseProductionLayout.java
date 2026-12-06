package com.quackers29.businesscraft.client.showcase;

import java.util.ArrayList;
import java.util.List;

/**
 * Plan of the production world: twelve towns placed the normal way and left alone. Used by the live
 * world ({@code tools/showcase-play.sh start --production}, {@link ShowcaseProductionWorld}) and the
 * headless {@code ProductionSimulation}. Pure data, so the plan is unit tested without Minecraft.
 *
 * <p>The towns sit on a 4 by 3 grid {@link #SPACING} blocks apart. Each gets a biome and one bundled kit for
 * that biome, chosen here instead of rolled, so every kit and every land of the bundled {@code biomes.csv}
 * (plains, forest, mountains, dry lands) appears and a run repeats exactly; Farming Village, Lumber Camp
 * and Mining Outpost appear twice, to see two towns with the same start compete. Nothing else is set: no
 * stock, population, upgrades or stalled recipes beyond what the kit and the land give.
 *
 * <p>The border is the bundled {@code general.defaultBorderRadius} ({@link #BORDER_RADIUS}). Placement
 * needs the sum of two radii (20) between centres; at 26 a town can grow its border by about 6 before the
 * neighbour check stops it, which the report shows.
 */
public final class ShowcaseProductionLayout {
    /** Value of {@code businesscraft.multiplayerSmoke} that selects the production world. */
    public static final String MODE = "play-production";
    /** The bundled {@code general.defaultBorderRadius}; the layout is planned around it. */
    public static final int BORDER_RADIUS = 10;
    /** Centre-to-centre spacing of the grid. */
    public static final int SPACING = 26;
    /**
     * Time scale of the live world: production and research run this many times faster, and every
     * contract timer and the research AI's daily window this many times shorter
     * ({@code ProductionTimeScale}), so the default ratios between them stay as they are.
     */
    public static final double TIME_SCALE = 20.0;
    /** Vanilla signs hold four lines of at most 15 characters in the default font. */
    public static final int SIGN_LINE_MAX = 15;
    /** Where the sign stands relative to its town centre (south of the pad), inside the 10-block border. */
    public static final int SIGN_DX = 3;
    public static final int SIGN_DZ = 6;
    /** Where a joining player stands, relative to the first town of the front row, facing north: mid-row. */
    public static final int VIEW_DX = SPACING * 3 / 2;
    public static final int VIEW_DZ = 16;

    /** One town: grid column and row (row 0 is the south row, rows go north), its biome kit and its biome. */
    public record TownSpec(String name, int column, int row, String kit, String biome) {
        public int dx(int spacing) {
            return column * spacing;
        }

        public int dz(int spacing) {
            return -row * spacing;
        }

        public int dx() {
            return dx(SPACING);
        }

        public int dz() {
            return dz(SPACING);
        }

        /** Name, the kit wrapped onto up to two lines, and "kit only". Each line fits a sign. */
        public List<String> sign() {
            List<String> lines = new ArrayList<>();
            lines.add(name.toUpperCase(java.util.Locale.ROOT));
            lines.addAll(wrap(kit, SIGN_LINE_MAX, 2));
            while (lines.size() < 3) {
                lines.add("");
            }
            lines.add("Kit only");
            return lines;
        }
    }

    public static final List<TownSpec> TOWNS = List.of(
            new TownSpec("Starterton", 0, 0, "Standard Settlement", "minecraft:plains"),
            new TownSpec("Granary", 1, 0, "Farming Village", "minecraft:plains"),
            new TownSpec("Fieldhaven", 2, 0, "Farming Village", "minecraft:plains"),
            new TownSpec("Highmark", 3, 0, "Balanced Hamlet", "minecraft:plains"),
            new TownSpec("Timbermill", 0, 1, "Lumber Camp", "minecraft:forest"),
            new TownSpec("Sawford", 1, 1, "Lumber Camp", "minecraft:taiga"),
            new TownSpec("Glade", 2, 1, "Mystic Glade", "minecraft:flower_forest"),
            new TownSpec("Gateway", 3, 1, "Tourist Gateway", "minecraft:plains"),
            new TownSpec("Highpeak", 0, 2, "Mining Outpost", "minecraft:stony_peaks"),
            new TownSpec("Stonecrag", 1, 2, "Mining Outpost", "minecraft:jagged_peaks"),
            new TownSpec("Oasis", 2, 2, "Oasis Settlement", "minecraft:desert"),
            new TownSpec("Goldport", 3, 2, "Rare Exotic Haven", "minecraft:desert"));

    private ShowcaseProductionLayout() {
    }

    public static int distance(TownSpec a, TownSpec b, int spacing) {
        int dx = a.dx(spacing) - b.dx(spacing);
        int dz = a.dz(spacing) - b.dz(spacing);
        return (int) Math.floor(Math.sqrt((double) dx * dx + (double) dz * dz));
    }

    /** Smallest centre-to-centre gap between any two towns at {@code spacing}. */
    public static int minDistance(int spacing) {
        int best = Integer.MAX_VALUE;
        for (int i = 0; i < TOWNS.size(); i++) {
            for (int j = i + 1; j < TOWNS.size(); j++) {
                best = Math.min(best, distance(TOWNS.get(i), TOWNS.get(j), spacing));
            }
        }
        return best;
    }

    public static String summary() {
        StringBuilder out = new StringBuilder();
        for (TownSpec town : TOWNS) {
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append(town.name()).append(" (").append(town.dx()).append(',').append(town.dz()).append(") ")
                    .append(town.kit()).append(" in ").append(town.biome());
        }
        return out.toString();
    }

    /** Words of {@code text} on lines of at most {@code width} characters; at most {@code maxLines}. */
    static List<String> wrap(String text, int width, int maxLines) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.trim().split("\\s+")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append(word);
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        if (lines.size() > maxLines) {
            throw new IllegalArgumentException("'" + text + "' does not fit " + maxLines + " sign lines");
        }
        return lines;
    }
}
