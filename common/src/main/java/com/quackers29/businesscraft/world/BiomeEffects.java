package com.quackers29.businesscraft.world;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.CsvConfig;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.data.parsers.DataParser;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.util.BCIds;

import java.util.ArrayList;
import java.util.List;

/**
 * What the land does to a town for its whole life, from {@code biomes.csv}: {@code input:}, {@code output:},
 * {@code stat:} and {@code speed:} effects by biome id, {@code #tag} or {@code *}. Every matching row applies
 * to a town in that biome; factors multiply with each other and with research.
 */
public final class BiomeEffects {
    public static final String CONFIG_FILE_NAME = "biomes.csv";
    private static final String HEADER = "biome_ids,display_name,effects";

    /** One row: the biomes it matches, its name and its effects. */
    public record Row(List<String> biomeIds, String displayName, List<Effect> effects, int lineNumber) {
        /** Whether this row applies to a town in {@code biomeId}. */
        public boolean matches(String biomeId) {
            for (String entry : biomeIds) {
                if (entry.equals("*")) {
                    return true;
                }
                if (biomeId == null) {
                    continue;
                }
                if (entry.startsWith("#") ? BiomeRegistry.isInTag(biomeId, entry) : entry.equals(biomeId)) {
                    return true;
                }
            }
            return false;
        }
    }

    // Immutable snapshot; a reload publishes a new list
    private static volatile List<Row> ROWS = List.of();

    private BiomeEffects() {
    }

    public static void load() {
        List<Row> rows = new ArrayList<>();
        ValidationReport report = ValidationReport.current();
        java.util.Map<String, Integer> firstLine = new java.util.HashMap<>();
        for (CsvConfig.Row row : CsvConfig.readTable(PlatformAccess.platform.getConfigDirectory(), CONFIG_FILE_NAME,
                HEADER, 2)) {
            String[] parts = row.columns();
            List<String> biomeIds = new ArrayList<>();
            for (String b : DataParser.tokens(parts[0])) {
                String id = b.startsWith("#") ? b.substring(1) : b;
                if (b.equals("*") || !id.isEmpty() && BCIds.tryParse(id) != null) {
                    biomeIds.add(b);
                } else {
                    report.error(CONFIG_FILE_NAME, row.lineNumber(), "'" + b + "' is not a biome id, #tag or *");
                }
            }
            if (biomeIds.isEmpty()) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), "no valid biome; row skipped");
                continue;
            }
            for (String b : biomeIds) {
                Integer earlier = firstLine.putIfAbsent(b, row.lineNumber());
                if (earlier != null && !b.equals("*")) {
                    report.warning(CONFIG_FILE_NAME, row.lineNumber(), "'" + b + "' is also on line " + earlier
                            + "; every matching row applies, so their factors multiply");
                }
            }
            List<Effect> effects;
            try {
                effects = DataParser.parseEffects(parts[2] == null ? "" : parts[2]);
            } catch (IllegalArgumentException e) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), e.getMessage() + "; row skipped");
                continue;
            }
            List<Effect> usable = new ArrayList<>();
            for (Effect effect : effects) {
                if (effect.isUnlock()) {
                    report.error(CONFIG_FILE_NAME, row.lineNumber(), "effect '" + effect
                            + "': a biome cannot unlock or grant; use a starting upgrade in kits.csv");
                } else {
                    usable.add(effect);
                }
            }
            rows.add(new Row(List.copyOf(biomeIds), parts[1] == null ? "" : parts[1], List.copyOf(usable),
                    row.lineNumber()));
        }
        ROWS = List.copyOf(rows);
    }

    /** Every loaded row, in file order. */
    public static List<Row> getAll() {
        return ROWS;
    }

    /** The effects of every row matching the biome, in file order. */
    public static List<Effect> effectsFor(String biomeId) {
        List<Effect> out = new ArrayList<>();
        for (Row row : ROWS) {
            if (row.matches(biomeId)) {
                out.addAll(row.effects());
            }
        }
        return out;
    }

    /** Replaces the rows, for tests. */
    public static void use(List<Row> rows) {
        ROWS = List.copyOf(rows);
    }
}
