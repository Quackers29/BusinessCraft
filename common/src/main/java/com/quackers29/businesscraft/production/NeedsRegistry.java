package com.quackers29.businesscraft.production;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.CsvConfig;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.data.parsers.DataParser;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.economy.ResourceRegistry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What villagers use up: {@code needs.csv}. Each need is a list of tiers in order of preference, each a resource
 * and an amount per cycle (usually per villager) with the happiness it gives when the town holds enough of it.
 * A town pays the need every cycle; one that cannot may starve ({@code unmet = starve}).
 *
 * <p>Every need also runs as an always-unlocked upkeep recipe (id = need id, group {@code upkeep}), so rates,
 * reserves, the production screen and the production report treat it like any other recipe. Needs run before
 * every recipe of {@code productions.csv}.
 */
public final class NeedsRegistry {
    public static final String CONFIG_FILE_NAME = "needs.csv";
    static final String HEADER = "need_id,display_name,min_pop,cycle_minutes,tiers,unmet,unmet_happiness";
    /** Group of the recipe a need runs as. */
    public static final String GROUP = "upkeep";

    /** One tier: a resource, its amount per cycle and the happiness it gives. */
    public record Tier(ResourceAmount amount, float happiness) {
        public String resourceId() {
            return amount.resourceId;
        }
    }

    /**
     * @param minPop a town with at most this many villagers does not pay the need; null means
     *               {@code production.minPopForUpkeep}
     * @param unmetHappiness happiness (usually negative) of a need the town holds none of
     * @param tierRecipes one recipe per tier, same id; a cycle runs the first tier the town can pay
     */
    public record Need(String id, String displayName, Integer minPop, float cycleMinutes, List<Tier> tiers,
            boolean starves, float unmetHappiness, List<ProductionRecipe> tierRecipes) {
        /** The first tier's recipe: what the need is listed and planned as. */
        public ProductionRecipe recipe() {
            return tierRecipes.get(0);
        }

        /** Builds a need, its tier recipes made from the tiers. */
        public static Need of(String id, String displayName, Integer minPop, float cycleMinutes, List<Tier> tiers,
                boolean starves, float unmetHappiness) {
            List<ProductionRecipe> recipes = new ArrayList<>();
            for (Tier tier : tiers) {
                recipes.add(new ProductionRecipe(id, displayName, cycleMinutes, List.of(tier.amount()), List.of(),
                        List.of(), GROUP, 1));
            }
            return new Need(id, displayName, minPop, cycleMinutes, List.copyOf(tiers), starves, unmetHappiness,
                    List.copyOf(recipes));
        }
    }

    // Immutable snapshot; a reload publishes a new map
    private static volatile Map<String, Need> NEEDS = Map.of();

    private NeedsRegistry() {
    }

    public static void load() {
        Map<String, Need> loaded = new LinkedHashMap<>();
        ValidationReport report = ValidationReport.current();
        for (CsvConfig.Row row : CsvConfig.readTable(PlatformAccess.platform.getConfigDirectory(), CONFIG_FILE_NAME,
                HEADER, 5)) {
            String[] c = row.columns();
            String id = c[0].trim();
            if (!id.matches("[A-Za-z0-9_]+")) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), "need_id '" + id
                        + "' may only use letters, digits and _; row skipped");
                continue;
            }
            if (loaded.containsKey(id)) {
                report.warning(CONFIG_FILE_NAME, row.lineNumber(),
                        "duplicate need_id '" + id + "'; later row replaces the earlier one");
            }
            String name = c[1].trim().isEmpty() ? id : c[1].trim();
            Integer minPop = null;
            String min = c[2].trim();
            if (!min.isEmpty()) {
                try {
                    minPop = Integer.parseInt(min);
                } catch (NumberFormatException e) {
                    minPop = -1;
                }
                if (minPop < 0) {
                    report.error(CONFIG_FILE_NAME, row.lineNumber(), id + ": min_pop '" + min
                            + "' must be a whole number of 0 or more; using production.minPopForUpkeep");
                    minPop = null;
                }
            }
            float cycle;
            try {
                cycle = DataParser.number(c[3], "cycle_minutes");
            } catch (IllegalArgumentException e) {
                cycle = -1;
            }
            if (!(cycle > 0)) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), id + ": cycle_minutes '" + c[3]
                        + "' must be a number above 0; row skipped");
                continue;
            }
            List<Tier> tiers = new ArrayList<>();
            boolean bad = false;
            for (String part : c[4].split(";")) {
                String text = part.trim();
                if (text.isEmpty()) {
                    continue;
                }
                int eq = text.lastIndexOf('=');
                try {
                    if (eq <= 0) {
                        throw new IllegalArgumentException("tier '" + text
                                + "' must be resource:amount=happiness, e.g. food:1*pop=50");
                    }
                    List<ResourceAmount> amounts = DataParser.parseResources(text.substring(0, eq));
                    if (amounts.size() != 1) {
                        throw new IllegalArgumentException("tier '" + text + "' must name one resource");
                    }
                    float happiness = DataParser.number(text.substring(eq + 1), "tier happiness");
                    if (ResourceRegistry.get(amounts.get(0).resourceId) == null) {
                        throw new IllegalArgumentException("tier '" + text + "' names "
                                + amounts.get(0).resourceId + ", which is not in items.csv");
                    }
                    tiers.add(new Tier(amounts.get(0), happiness));
                } catch (IllegalArgumentException e) {
                    report.error(CONFIG_FILE_NAME, row.lineNumber(), id + ": " + e.getMessage() + "; row skipped");
                    bad = true;
                    break;
                }
            }
            if (bad) {
                continue;
            }
            if (tiers.isEmpty()) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), id + ": no tiers; row skipped");
                continue;
            }
            String unmet = c.length > 5 && c[5] != null ? c[5].trim() : "";
            if (!unmet.isEmpty() && !unmet.equals("starve")) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), id + ": unmet '" + unmet
                        + "' must be blank or starve; using blank");
                unmet = "";
            }
            float unmetHappiness = 0f;
            String unhappy = c.length > 6 && c[6] != null ? c[6].trim() : "";
            if (!unhappy.isEmpty()) {
                try {
                    unmetHappiness = DataParser.number(unhappy, "unmet_happiness");
                } catch (IllegalArgumentException e) {
                    report.error(CONFIG_FILE_NAME, row.lineNumber(), id + ": unmet_happiness '" + unhappy
                            + "' must be a number; using 0");
                }
            }
            loaded.put(id, Need.of(id, name, minPop, cycle, tiers, unmet.equals("starve"), unmetHappiness));
        }
        NEEDS = Collections.unmodifiableMap(loaded);
        ProductionRegistry.rebuild();
    }

    /** The current needs map, to tell when it was replaced. */
    static Object snapshot() {
        return NEEDS;
    }

    public static Need get(String id) {
        return id == null ? null : NEEDS.get(id);
    }

    public static boolean isNeed(String id) {
        return get(id) != null;
    }

    public static Collection<Need> getAll() {
        return NEEDS.values();
    }

    /** A need's tier recipes, or just the recipe itself for any other recipe. */
    public static List<ProductionRecipe> variants(ProductionRecipe recipe) {
        Need need = get(recipe.getId());
        return need != null ? need.tierRecipes() : List.of(recipe);
    }

    /** The recipes needs run as, in file order. */
    static List<ProductionRecipe> recipes() {
        List<ProductionRecipe> out = new ArrayList<>();
        for (Need need : NEEDS.values()) {
            out.add(need.recipe());
        }
        return out;
    }

    /** Replaces the needs, for tests. */
    public static void use(Collection<Need> needs) {
        Map<String, Need> map = new LinkedHashMap<>();
        for (Need need : needs) {
            map.put(need.id(), need);
        }
        NEEDS = Collections.unmodifiableMap(map);
        ProductionRegistry.rebuild();
    }
}
