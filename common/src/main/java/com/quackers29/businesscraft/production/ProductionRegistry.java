package com.quackers29.businesscraft.production;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.CsvConfig;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.data.parsers.Condition;
import com.quackers29.businesscraft.data.parsers.DataParser;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class ProductionRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProductionRegistry.class);
    // Immutable snapshot; a reload publishes a new map, so readers never see a partial one.
    private static volatile Map<String, ProductionRecipe> RECIPES = Map.of();
    /** Needs' recipes first ({@code needs.csv}), then this file's; rebuilt when either changes. */
    private static volatile Combined combined = new Combined(null, -1, null, List.of());

    private record Combined(Map<String, ProductionRecipe> recipes, int size, Object needs,
            List<ProductionRecipe> all) {
    }
    private static final String CONFIG_FILE_NAME = "productions.csv";
    private static final String HEADER =
            "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches";

    public static void load() {
        // Insertion order is the CSV row order, which recipes run and are listed in
        Map<String, ProductionRecipe> loaded = new LinkedHashMap<>();
        ValidationReport report = ValidationReport.current();

        for (CsvConfig.Row row : CsvConfig.readTable(PlatformAccess.platform.getConfigDirectory(), CONFIG_FILE_NAME,
                HEADER, 6)) {
            String[] parts = row.columns();
            String id = parts[0];
            String displayName = parts[1];
            if (id.isEmpty()) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), "empty prod_id; row skipped");
                continue;
            }
            if (loaded.containsKey(id)) {
                report.warning(CONFIG_FILE_NAME, row.lineNumber(),
                        "duplicate prod_id '" + id + "'; later row replaces the earlier one");
            }

            float cycleTime = 1.0f;
            try {
                cycleTime = DataParser.number(parts[2], "base_cycle_time_minutes");
            } catch (IllegalArgumentException e) {
                report.warning(CONFIG_FILE_NAME, row.lineNumber(),
                        "invalid cycle time '" + parts[2] + "' for " + id + "; using " + cycleTime);
            }
            if (cycleTime <= 0) {
                report.warning(CONFIG_FILE_NAME, row.lineNumber(),
                        "cycle time of " + cycleTime + " for " + id + " must be above 0");
            }

            try {
                List<ResourceAmount> inputs = DataParser.parseResources(parts[3]);
                List<Condition> conditions = DataParser.parseConditions(parts[4]);
                List<ResourceAmount> outputs = DataParser.parseResources(parts[5]);
                String group = parts[6] == null ? "" : parts[6].trim();
                if (!group.isEmpty() && !group.matches("[A-Za-z0-9_]+")) {
                    report.error(CONFIG_FILE_NAME, row.lineNumber(), id + ": group '" + group
                            + "' may only use letters, digits and _; group left empty");
                    group = "";
                }
                int maxBatches = 1;
                String batches = parts.length > 7 && parts[7] != null ? parts[7].trim() : "";
                if (!batches.isEmpty()) {
                    try {
                        maxBatches = Integer.parseInt(batches);
                    } catch (NumberFormatException e) {
                        maxBatches = 0;
                    }
                    if (maxBatches < 1) {
                        report.error(CONFIG_FILE_NAME, row.lineNumber(), id + ": max_batches '" + batches
                                + "' must be a whole number of 1 or more; using 1");
                        maxBatches = 1;
                    }
                }
                loaded.put(id, new ProductionRecipe(id, displayName, cycleTime, inputs, outputs, conditions, group,
                        maxBatches));
                LOGGER.info("Registered production: {} (Time: {})", id, cycleTime);
            } catch (IllegalArgumentException e) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), id + ": " + e.getMessage() + "; row skipped");
            }
        }

        RECIPES = Collections.unmodifiableMap(loaded);
        rebuild();
    }

    /** Drops the combined list so the next read rebuilds it. */
    static void rebuild() {
        combined = new Combined(null, -1, null, List.of());
    }

    /** A recipe of productions.csv, or the recipe a need of needs.csv runs as (the need wins a clash). */
    public static ProductionRecipe get(String id) {
        NeedsRegistry.Need need = NeedsRegistry.get(id);
        return need != null ? need.recipe() : RECIPES.get(id);
    }

    /** Needs' recipes, then productions.csv's in file order: the order they run in. */
    public static Collection<ProductionRecipe> getAll() {
        Object needs = NeedsRegistry.snapshot();
        if (NeedsRegistry.getAll().isEmpty()) {
            return RECIPES.values();
        }
        Map<String, ProductionRecipe> recipes = RECIPES;
        Combined c = combined;
        if (c.recipes() != recipes || c.size() != recipes.size() || c.needs() != needs) {
            List<ProductionRecipe> all = new java.util.ArrayList<>(NeedsRegistry.recipes());
            for (ProductionRecipe recipe : recipes.values()) {
                if (!NeedsRegistry.isNeed(recipe.getId())) {
                    all.add(recipe);
                }
            }
            c = new Combined(recipes, recipes.size(), needs, List.copyOf(all));
            combined = c;
        }
        return c.all();
    }

    /** The recipes of productions.csv only. */
    public static Collection<ProductionRecipe> getFileRecipes() {
        return RECIPES.values();
    }
}
