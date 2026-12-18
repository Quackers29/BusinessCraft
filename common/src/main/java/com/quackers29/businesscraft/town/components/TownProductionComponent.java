package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.data.parsers.AmountExpression;
import com.quackers29.businesscraft.data.parsers.Condition;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.town.Town;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

public class TownProductionComponent implements TownComponent {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownProductionComponent.class);

    /**
     * Tourist generation recipe id in productions.csv. Owned by the tourist system
     * (Option C): ticked via {@link #tickTourismRecipe()}, never by {@link #tick()}.
     */
    public static final String TOURISM_RECIPE_ID = "tourism";
    /** The need of needs.csv the bundled config names for food, for code that still asks for "the" food need. */
    public static final String DIET_NEED_ID = "diet";
    /** The tax recipe: collecting it costs {@code production.taxHappinessPenalty} happiness. */
    public static final String TAX_RECIPE_ID = "taxes";
    /** Stall reason of a batchable recipe left without labour because its outputs are stocked. */
    public static final String STOCKED_REASON = "stocked";
    public static final String CHEAPER_TO_BUY_REASON = "cheaper_to_buy";

    /** What a recipe is doing right now. */
    public enum RecipeState {
        /** Advancing towards its next cycle. */
        RUNNING,
        /** Food upkeep the town cannot pay: it still advances, and costs villagers when it ends. */
        STARVING,
        /** No upgrade has unlocked it. */
        LOCKED,
        /** Food upkeep in a town too small to owe any. */
        NOT_NEEDED,
        /** Tourist generation while the tourist system is off. */
        SWITCHED_OFF,
        UNMET_CONDITION,
        MISSING_INPUT,
        OUTPUT_BLOCKED,
        /** A batchable recipe whose outputs are all above the sell target and not on sale: it gets no labour. */
        STOCKED,
        /** A batchable recipe whose goods cost the town more to make than to buy: it gets no labour. */
        CHEAPER_TO_BUY
    }

    /**
     * @param detail    the missing resource id for {@code MISSING_INPUT}, the block reason (such as
     *                  {@code output_full:food}) for {@code OUTPUT_BLOCKED}, otherwise null
     * @param condition the condition that fails for {@code UNMET_CONDITION}, otherwise null
     */
    public record RecipeStatus(RecipeState state, String detail, Condition condition) {
        private static RecipeStatus of(RecipeState state) {
            return new RecipeStatus(state, null, null);
        }

        public boolean isAdvancing() {
            return state == RecipeState.RUNNING || state == RecipeState.STARVING;
        }
    }

    private final Town town;
    private final Map<String, Float> recipeProgress = new HashMap<>(); // recipeId -> minutes accumulated
    private final FractionalCarry carry = new FractionalCarry();
    /** Last stall reason per recipe. In memory only; a reload logs the stall once. */
    private final Map<String, String> stallState = new HashMap<>();
    /**
     * Batches per cycle each batchable recipe ran in its latest allocation (0 while it got no labour). Rates
     * read this, a step behind, so reserves and the allocation do not chase each other.
     */
    private final Map<String, Integer> lastBatches = new HashMap<>();
    /**
     * Emeralds one work unit is worth to this town: the value added per work unit of the last recipe its labour
     * went to, smoothed; {@code economy.wage} while labour is idle. Prices labour in the town's own costs.
     */
    private double shadowWage = Double.NaN;

    public TownProductionComponent(Town town) {
        this.town = town;
    }

    private record ResolvedResource(String id, float amount) {
    }

    /** What the cycles of one recipe moved during one step; reported as a single completion. */
    private static final class StepTotals {
        private final Map<String, Long> consumed = new java.util.LinkedHashMap<>();
        private final Map<String, Long> produced = new java.util.LinkedHashMap<>();
        private long outputUnits;
        private boolean completed;
    }

    private final AmountExpression.Variables variables = new AmountExpression.Variables() {
        @Override
        public float population() {
            return town.getPopulation();
        }

        @Override
        public float happiness() {
            return town.getHappiness();
        }

        @Override
        public float workUnits() {
            return town.getWorkUnits();
        }

        @Override
        public float modifier(String name) {
            // An unknown name has modifier 0, which zeroes the amount
            return town.getUpgrades().getModifier(name);
        }
    };



    private ResolvedResource resolveDynamicAmount(ResourceAmount amount) {
        return new ResolvedResource(amount.parsed.resourceId(), amount.parsed.evaluate(variables));
    }

    /** One input of a recipe for this town: the amount times every {@code input:} factor covering it. */
    private ResolvedResource resolveInput(ProductionRecipe recipe, ResourceAmount amount) {
        return scaled(recipe, amount, com.quackers29.businesscraft.data.parsers.Effect.Verb.INPUT);
    }

    /** One output of a recipe for this town: the amount times every {@code output:} factor covering it. */
    private ResolvedResource resolveOutput(ProductionRecipe recipe, ResourceAmount amount) {
        return scaled(recipe, amount, com.quackers29.businesscraft.data.parsers.Effect.Verb.OUTPUT);
    }

    private ResolvedResource scaled(ProductionRecipe recipe, ResourceAmount amount,
            com.quackers29.businesscraft.data.parsers.Effect.Verb verb) {
        ResolvedResource base = resolveDynamicAmount(amount);
        float factor = town.getUpgrades().recipeFactor(verb, recipe.getId(), recipe.getGroup(), base.id());
        return factor == 1f ? base : new ResolvedResource(base.id(), base.amount() * factor);
    }

    private final CoarseStep productionStep = new CoarseStep();
    private final CoarseStep tourismStep = new CoarseStep();
    private int stepCount = 0;
    private static final int LOG_INTERVAL_STEPS = 5;
    /** Bounds the work one step can do for a recipe whose cycle is far shorter than a step. */
    private static final int MAX_CYCLES_PER_STEP = 100;
    private boolean shouldLog = false;
    /** Ticks between persistence marks while any recipe is advancing. */
    private static final int PROGRESS_SAVE_INTERVAL_TICKS = 100;
    private boolean progressAdvanced = false;
    private int progressSaveTicks = 0;
    /** Set while a surplus check is adding up recipes, so a nested surplus condition cannot recurse. */
    private boolean evaluatingSurplus = false;
    /** Surplus answers by resource id for the step in progress; null between steps. */
    private Map<String, Boolean> surplusCache;
    /**
     * Use and fallback rates by resource, worked out once for every resource while a step is running and dropped
     * whenever the step changes the town (a recipe runs, a batch count changes). Outside a step there is no cache.
     */
    private boolean cachingRates = false;
    private Map<String, Float> consumptionCache;
    private Map<String, Float> fallbackCache;

    /** Call once per game tick. Recipes advance once per {@link CoarseStep#TICKS}. */
    @Override
    public void tick() {
        if (productionStep.advance()) {
            step();
        }
    }

    private void step() {
        shouldLog = (++stepCount % LOG_INTERVAL_STEPS == 0);
        surplusCache = new HashMap<>();
        cachingRates = true;
        clearRates();

        if (shouldLog)
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                    "TownProductionComponent step - Town: {}, Upgrades: {}",
                    town.getName(), town.getUpgrades().getUnlockedNodes());

        updateHappiness();
        clearRates();

        boolean allocate = ProductionConfig.get().labourAllocation;
        java.util.List<ProductionRecipe> batchable = new java.util.ArrayList<>();
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            // Tourism is owned by the tourist system — see tickTourismRecipe()
            if (TOURISM_RECIPE_ID.equals(recipe.getId())) {
                continue;
            }

            // Check unlock status
            if (town.getUpgrades().getModifier(recipe.getId()) <= 0) {
                if (shouldLog)
                    DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, "Recipe {} is locked (Modifier: {})",
                            recipe.getId(), town.getUpgrades().getModifier(recipe.getId()));
                continue; // Locked
            }

            if (allocate && recipe.isBatchable()) {
                batchable.add(recipe); // gets labour below, once everything else has run
            } else {
                processRecipe(recipe, 1, 0L);
            }
        }
        if (!batchable.isEmpty()) {
            allocateLabour(batchable);
        }
        surplusCache = null;
        cachingRates = false;
        clearRates();
    }

    /**
     * Runs {@code action} with the per-resource consumption/fallback rate cache enabled for this town,
     * avoiding repeated full-recipe scans across a single contract or wants pass.
     */
    public void withCachedRates(Runnable action) {
        if (cachingRates) {
            action.run();
            return;
        }
        cachingRates = true;
        clearRates();
        try {
            action.run();
        } finally {
            cachingRates = false;
            clearRates();
        }
    }

    public void clearRates() {
        consumptionCache = null;
        fallbackCache = null;
    }

    /**
     * Gives the town's work units to its batchable recipes. Recipes that make an upkeep input the town has
     * under {@code economy.upkeepEmergencyHours} of go first and may use every work unit. The rest are ranked by
     * value added per work unit at the town's own prices. Each may always run one batch per cycle, as a recipe
     * outside the allocator does; batches past the first leave {@code production.labourReservePercent} of the
     * work unit cap unspent. A recipe whose outputs are all above the sell target, and not on sale, gets none;
     * so does one whose goods cost the town more to make than to buy ({@link #isCheaperToBuy}).
     */
    private void allocateLabour(java.util.List<ProductionRecipe> recipes) {
        long held = (long) Math.floor(town.getUpgrades().getModifier("wu_cap")
                * ProductionConfig.get().labourReservePercent / 100.0);
        java.util.List<ProductionRecipe> upkeepFirst = new java.util.ArrayList<>();
        java.util.List<ProductionRecipe> ranked = new java.util.ArrayList<>();
        Map<String, Double> value = new HashMap<>();
        double best = Double.NaN;
        for (ProductionRecipe recipe : recipes) {
            double v = valuePerWorkUnit(recipe);
            value.put(recipe.getId(), v);
            if (v != Double.MAX_VALUE && !(v <= best)) {
                best = v;
            }
        }
        for (ProductionRecipe recipe : recipes) {
            if (feedsShortUpkeep(recipe)) {
                upkeepFirst.add(recipe);
            } else if (isStocked(recipe)) {
                if (!Integer.valueOf(0).equals(lastBatches.put(recipe.getId(), 0))) {
                    clearRates();
                }
                transitionStall(recipe.getId(), STOCKED_REASON);
            } else if (isCheaperToBuy(recipe)) {
                if (!Integer.valueOf(0).equals(lastBatches.put(recipe.getId(), 0))) {
                    clearRates();
                }
                transitionStall(recipe.getId(), CHEAPER_TO_BUY_REASON);
            } else {
                ranked.add(recipe);
            }
        }
        // Recompute values for ranked recipes only if any earlier recipe changed lastBatches and invalidated rates
        if (consumptionCache == null && !ranked.isEmpty()) {
            for (ProductionRecipe recipe : ranked) {
                value.put(recipe.getId(), valuePerWorkUnit(recipe));
            }
        }
        // Stable sort: equal values keep file order
        ranked.sort((a, b) -> Double.compare(value.get(b.getId()), value.get(a.getId())));
        double marginal = Double.NaN;
        for (ProductionRecipe recipe : upkeepFirst) {
            int ran = processRecipe(recipe, recipe.getMaxBatches(), 0L);
            if (ran > 0) {
                marginal = valuePerWorkUnit(recipe);
            }
        }
        for (ProductionRecipe recipe : ranked) {
            int ran = processRecipe(recipe, recipe.getMaxBatches(), held);
            if (ran > 0) {
                marginal = value.get(recipe.getId()); // ranked order: the last one funded is the margin
            }
        }
        updateShadowWage(marginal, best);
    }

    /**
     * Moves the shadow wage towards the value per work unit of the last recipe given labour this step. Work
     * units at their cap mean labour is idle: the target is {@code economy.idleWageShare} of the value per work
     * unit of the town's best unlocked recipe ({@code best}), what the town gives up by leaving the labour idle,
     * never below the {@code economy.wage} floor. A step where no ranked recipe completed a cycle and labour is
     * not idle tells nothing and changes nothing.
     */
    private void updateShadowWage(double marginal, double best) {
        com.quackers29.businesscraft.config.EconomyConfig config = com.quackers29.businesscraft.config.EconomyConfig.get();
        boolean idle = town.getWorkUnits() >= (long) town.getUpgrades().getModifier("wu_cap");
        double target;
        if (idle) {
            target = Double.isNaN(best) ? config.wage : config.idleWageShare * best;
        } else if (!Double.isNaN(marginal)) {
            target = marginal == Double.MAX_VALUE ? config.maxWage : marginal;
        } else {
            return;
        }
        target = Math.max(config.wage, Math.min(config.maxWage, target));
        double current = getShadowWage();
        shadowWage = current + (target - current) * config.wageSmoothing;
    }

    /** Emeralds one work unit is worth to this town now, never below {@code economy.wage}. */
    public double getShadowWage() {
        com.quackers29.businesscraft.config.EconomyConfig config = com.quackers29.businesscraft.config.EconomyConfig.get();
        double wage = Double.isNaN(shadowWage) ? config.wage : shadowWage;
        return Math.max(config.wage, Math.min(Math.max(config.wage, config.maxWage), wage));
    }

    /** The stored shadow wage, NaN when none has been worked out yet. */
    public double getStoredShadowWage() {
        return shadowWage;
    }

    /** Sets the stored shadow wage, from a save. */
    public void restoreShadowWage(double wage) {
        shadowWage = wage;
    }

    /**
     * Makes something a need ({@code needs.csv}) uses while the town holds less than
     * {@code economy.upkeepEmergencyHours} of it: an emergency, made before anything else whatever it costs.
     * Between that and the buy target the town buys or makes it as the market says.
     */
    private boolean feedsShortUpkeep(ProductionRecipe recipe) {
        double hours = com.quackers29.businesscraft.config.EconomyConfig.get().upkeepEmergencyHours;
        for (com.quackers29.businesscraft.production.NeedsRegistry.Need need
                : com.quackers29.businesscraft.production.NeedsRegistry.getAll()) {
            if (isUpkeepExempt(need.recipe())) {
                continue;
            }
            for (ResourceAmount input : plannedTier(need).getInputs()) {
                String id = input.parsed.resourceId();
                if (makes(recipe, id) && town.getResourceCount(id) < town.getReserves().usePerHour(id) * hours) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The recipe's batch costs the town more than {@code economy.makeOrBuyMargin} times what its goods are worth
     * at the town's local prices: buying them is cheaper ({@code economy.buyWhenCheaper}). The batch cost prices
     * labour at the shadow wage and items at the town's own cost or the market, whichever is lower. A recipe that
     * makes no priced good is never cheaper to buy. Below its buy target, or below what research worth starting
     * costs, the town only leaves a good to the market while another town has it on auction or a purchase of it is on its way;
     * otherwise it makes it anyway.
     */
    public boolean isCheaperToBuy(ProductionRecipe recipe) {
        com.quackers29.businesscraft.config.EconomyConfig config = com.quackers29.businesscraft.config.EconomyConfig.get();
        if (!config.buyWhenCheaper) {
            return false;
        }
        double worth = 0;
        for (ResourceAmount output : recipe.getOutputs()) {
            ResolvedResource r = resolveOutput(recipe, output);
            if (r.id().equals(com.quackers29.businesscraft.mc.Currency.ledgerId())) {
                return false; // makes money: no market to buy it from
            }
            if (com.quackers29.businesscraft.economy.ResourceRegistry.get(r.id()) != null) {
                worth += r.amount() * com.quackers29.businesscraft.economy.TownMarket.unitPrice(town, r.id());
            }
        }
        if (!(worth > 0) || town.getCosts().batchCost(recipe) <= worth * config.makeOrBuyMargin) {
            return false;
        }
        for (ResourceAmount output : recipe.getOutputs()) {
            String id = output.parsed.resourceId();
            if (com.quackers29.businesscraft.economy.ResourceRegistry.get(id) != null
                    && (town.getResourceCount(id) < town.getReserves().buyTarget(id)
                            || town.getWantedResources().getOrDefault(id, 0L) < 0 // a deficit research wants
                            || researchNeedsMore(id))
                    && town.getInTransitResourceCount(id) <= 0
                    && !town.getContracts().isOnSaleElsewhere(id)) {
                return false; // short and nobody to buy from: make it
            }
        }
        return true;
    }

    /** A research node worth starting (AI score at least the minimum) costs more of the resource than the town holds. */
    private boolean researchNeedsMore(String resourceId) {
        long held = town.getResourceCount(resourceId);
        for (Map.Entry<String, Float> entry : town.getUpgrades().getAiScores().entrySet()) {
            if (entry.getValue() < com.quackers29.businesscraft.town.ai.TownResearchAI.MIN_SCORE) {
                continue;
            }
            for (ResourceAmount cost : town.getUpgrades().getUpgradeCost(entry.getKey())) {
                if (cost.resourceId.equals(resourceId) && held < Math.ceil(cost.amount)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean makes(ProductionRecipe recipe, String resourceId) {
        for (ResourceAmount output : recipe.getOutputs()) {
            if (output.parsed.resourceId().equals(resourceId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Every item the recipe makes is above the town's sell target and the town is not selling it. A recipe with
     * no item outputs is never stocked.
     */
    public boolean isStocked(ProductionRecipe recipe) {
        boolean any = false;
        for (ResourceAmount output : recipe.getOutputs()) {
            String id = output.parsed.resourceId();
            if (com.quackers29.businesscraft.economy.ResourceRegistry.get(id) == null) {
                continue;
            }
            any = true;
            if (town.getTotalResourceCount(id) <= town.getReserves().sellTarget(id)
                    || town.getContracts().isListingForSale(id)) {
                return false;
            }
        }
        return any;
    }

    /**
     * (Town price of one batch's item outputs - town price of its item inputs) / its work units. A recipe that
     * takes no work units ranks first.
     */
    public double valuePerWorkUnit(ProductionRecipe recipe) {
        double made = 0;
        for (ResourceAmount output : recipe.getOutputs()) {
            ResolvedResource r = resolveOutput(recipe, output);
            if (com.quackers29.businesscraft.economy.ResourceRegistry.get(r.id()) != null) {
                made += r.amount() * com.quackers29.businesscraft.economy.TownMarket.unitPrice(town, r.id());
            }
        }
        double used = 0;
        double labour = 0;
        for (ResourceAmount input : recipe.getInputs()) {
            ResolvedResource r = resolveInput(recipe, input);
            if (r.id().equals("wu")) {
                labour += r.amount();
            } else if (com.quackers29.businesscraft.economy.ResourceRegistry.get(r.id()) != null) {
                used += r.amount() * com.quackers29.businesscraft.economy.TownMarket.unitPrice(town, r.id());
            }
        }
        return labour <= 0 ? Double.MAX_VALUE : (made - used) / labour;
    }

    /** Batches per cycle a recipe counts with in rates: its latest allocation, 1 when not allocated. */
    private int rateBatches(ProductionRecipe recipe) {
        if (!ProductionConfig.get().labourAllocation || !recipe.isBatchable()) {
            return 1;
        }
        return lastBatches.getOrDefault(recipe.getId(), 1);
    }

    /** Batches per cycle each batchable recipe got in its latest allocation. */
    public Map<String, Integer> getLastBatches() {
        return java.util.Collections.unmodifiableMap(lastBatches);
    }

    /**
     * Call once per game tick. Advances the tourism production recipe when the tourist system is enabled.
     * Uses the same processRecipe path as economy recipes (cycle time, inputs,
     * conditions, tourist_cap stall) so server owners tune tourism via productions.csv.
     * Must not be called from {@link #tick()} — that loop skips this recipe id.
     */
    public void tickTourismRecipe() {
        if (!tourismStep.advance()) {
            return;
        }
        ProductionRecipe recipe = ProductionRegistry.get(TOURISM_RECIPE_ID);
        if (recipe == null) {
            return;
        }
        if (town.getUpgrades().getModifier(TOURISM_RECIPE_ID) <= 0) {
            return;
        }
        surplusCache = new HashMap<>();
        processRecipe(recipe, 1, 0L);
        surplusCache = null;
    }

    /**
     * Call once per game tick, after the recipes. Progress creeps without marking the town, so
     * while any recipe advances the save is flagged at a coarse interval.
     */
    public void markProgressForSave() {
        if (!progressAdvanced) {
            return;
        }
        progressAdvanced = false;
        progressSaveTicks += CoarseStep.TICKS;
        if (progressSaveTicks >= PROGRESS_SAVE_INTERVAL_TICKS) {
            progressSaveTicks = 0;
            town.markSaveNeeded();
        }
    }

    private void transitionStall(String recipeId, String reason) {
        String previous = stallState.get(recipeId);
        if (reason == null) {
            if (previous != null) {
                stallState.remove(recipeId);
                com.quackers29.businesscraft.api.ProductionTelemetry.get().recipeStall(
                        town, recipeId, previous, null);
            }
            return;
        }
        if (reason.equals(previous)) {
            return;
        }
        stallState.put(recipeId, reason);
        com.quackers29.businesscraft.api.ProductionTelemetry.get().recipeStall(
                town, recipeId, previous, reason);
    }

    /** True for a need ({@code needs.csv}) in a town too small to owe it. */
    private boolean isUpkeepExempt(ProductionRecipe recipe) {
        com.quackers29.businesscraft.production.NeedsRegistry.Need need =
                com.quackers29.businesscraft.production.NeedsRegistry.get(recipe.getId());
        return need != null && town.getPopulation() <= minPop(need);
    }

    /**
     * For a need, the recipe of its first tier the town holds enough of for a cycle (its planned tier when it
     * can pay none, so the cycle goes unmet on it); any other recipe as it is.
     */
    public ProductionRecipe activeTier(ProductionRecipe recipe) {
        com.quackers29.businesscraft.production.NeedsRegistry.Need need =
                com.quackers29.businesscraft.production.NeedsRegistry.get(recipe.getId());
        if (need == null || need.tierRecipes().size() == 1) {
            return recipe;
        }
        for (ProductionRecipe tier : need.tierRecipes()) {
            if (findMissingInput(tier, 1, 0L) == null) {
                return tier;
            }
        }
        return plannedTier(need);
    }

    /**
     * For a need, the tier the town plans on (rates, reserves, wants): its first tier whose resource the town
     * holds a cycle of or can make, else its last tier. Any other recipe as it is.
     */
    public ProductionRecipe plannedRecipe(ProductionRecipe recipe) {
        com.quackers29.businesscraft.production.NeedsRegistry.Need need =
                com.quackers29.businesscraft.production.NeedsRegistry.get(recipe.getId());
        return need == null || need.tierRecipes().size() == 1 ? recipe : plannedTier(need);
    }

    private ProductionRecipe plannedTier(com.quackers29.businesscraft.production.NeedsRegistry.Need need) {
        java.util.List<ProductionRecipe> tiers = need.tierRecipes();
        for (int i = 0; i < tiers.size() - 1; i++) {
            if (obtainable(tiers.get(i))) {
                return tiers.get(i);
            }
        }
        return tiers.get(tiers.size() - 1);
    }

    /** The town holds a cycle of the tier's resource, or has a recipe unlocked that makes it. */
    private boolean obtainable(ProductionRecipe tier) {
        ResolvedResource r = resolveInput(tier, tier.getInputs().get(0));
        return town.getResourceCount(r.id()) >= Math.max(1f, r.amount()) || town.getCosts().canMake(r.id());
    }

    /**
     * Use per minute the town keeps in reserve for needs' fallback tiers: for each need, the share
     * {@code economy.needFallbackShare} of what the first obtainable tier below its planned one would use.
     */
    public float getNeedFallbackRate(String resourceId) {
        if (cachingRates) {
            if (fallbackCache == null) {
                fallbackCache = needFallbackRates();
            }
            return fallbackCache.getOrDefault(resourceId, 0f);
        }
        return needFallbackRates().getOrDefault(resourceId, 0f);
    }

    /** {@link #getNeedFallbackRate} for every resource, in one pass. */
    private Map<String, Float> needFallbackRates() {
        Map<String, Float> perMinute = new HashMap<>();
        for (com.quackers29.businesscraft.production.NeedsRegistry.Need need
                : com.quackers29.businesscraft.production.NeedsRegistry.getAll()) {
            java.util.List<ProductionRecipe> tiers = need.tierRecipes();
            if (tiers.size() < 2 || isUpkeepExempt(need.recipe())) {
                continue;
            }
            int planned = tiers.indexOf(plannedTier(need));
            ProductionRecipe fallback = null;
            for (int i = planned + 1; i < tiers.size(); i++) {
                if (i == tiers.size() - 1 || obtainable(tiers.get(i))) {
                    fallback = tiers.get(i);
                    break;
                }
            }
            if (fallback == null) {
                continue;
            }
            ResolvedResource r = resolveInput(fallback, fallback.getInputs().get(0));
            float cycle = getEffectiveCycleTime(fallback);
            if (cycle > 0) {
                perMinute.merge(r.id(), (float) (r.amount() / cycle
                        * com.quackers29.businesscraft.config.EconomyConfig.get().needFallbackShare), Float::sum);
            }
        }
        return perMinute;
    }

    /** A need's {@code min_pop}, or {@code production.minPopForUpkeep} when the CSV leaves it blank. */
    private static int minPop(com.quackers29.businesscraft.production.NeedsRegistry.Need need) {
        return need.minPop() != null ? need.minPop() : ProductionConfig.get().minPopForUpkeep;
    }

    /**
     * Advances one recipe by a step.
     *
     * @param maxBatches most batches a completed cycle may run (1 for a recipe outside the allocator)
     * @param heldWorkUnits work units extra batches must leave unspent; the first batch may use any
     */
    private int processRecipe(ProductionRecipe recipe, int maxBatches, long heldWorkUnits) {
        recipe = activeTier(recipe);
        if (isUpkeepExempt(recipe)) {
            recipeProgress.put(recipe.getId(), 0f);
            transitionStall(recipe.getId(), null);
            return 0;
        }

        // Check conditions
        Condition unmet = firstUnmetCondition(recipe);
        if (unmet != null) {
            recipeProgress.put(recipe.getId(), 0f);
            // Names the condition, so a log can tell which one held the recipe back.
            transitionStall(recipe.getId(), "condition:" + unmet);
            return 0;
        }

        float effectiveTime = getEffectiveCycleTime(recipe);
        // A need advances even when the town cannot pay it, and goes unmet when the cycle ends
        com.quackers29.businesscraft.production.NeedsRegistry.Need need =
                com.quackers29.businesscraft.production.NeedsRegistry.get(recipe.getId());
        boolean upkeep = need != null;
        boolean allocated = ProductionConfig.get().labourAllocation && recipe.isBatchable();
        String missingInput = findMissingInput(recipe, 1, 0L);

        // A town that cannot pay upkeep still advances it, and starves when the cycle ends
        if (missingInput != null && !upkeep) {
            // Short of labour: the recipe waits with its progress, like a full store. Short of a
            // material: the cycle starts again when it arrives.
            if (!"wu".equals(missingInput)) {
                recipeProgress.put(recipe.getId(), 0f);
            }
            if (allocated) {
                lastBatches.put(recipe.getId(), 0);
            }
            transitionStall(recipe.getId(), "missing_input:" + missingInput);
            return 0;
        }

        // Check Space for Outputs (Stalling logic)
        if (missingInput == null) {
            String blocked = outputBlockReason(recipe);
            if (blocked != null) {
                if (shouldLog)
                    DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                            "Recipe {} stalled: {}", recipe.getId(), blocked);
                transitionStall(recipe.getId(), blocked);
                return 0; // Stall, keeping progress
            }
        }

        // Advance Progress
        transitionStall(recipe.getId(), null);
        float cycleTime = Math.max(effectiveTime, CoarseStep.MINUTES / MAX_CYCLES_PER_STEP);
        // Progress above one cycle means the cycle got shorter; that is one cycle due, not several
        float progress = Math.min(recipeProgress.getOrDefault(recipe.getId(), 0f), cycleTime) + CoarseStep.MINUTES;
        progressAdvanced = true;

        if (shouldLog)
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, "Recipe {} progress: {}/{} minutes",
                    recipe.getId(), progress, cycleTime);

        // The time past a completed cycle counts towards the next one, so cycles that are not a whole
        // number of steps (or shorter than a step) keep their rate
        StepTotals totals = new StepTotals();
        int batchesRun = 0;
        for (int cycles = 0; cycles < MAX_CYCLES_PER_STEP && CoarseStep.reached(progress, cycleTime); cycles++) {
            if (cycles > 0) {
                if (isUpkeepExempt(recipe) || !checkConditions(recipe)) {
                    break;
                }
                missingInput = findMissingInput(recipe, 1, 0L);
                if (missingInput != null ? !upkeep : outputBlockReason(recipe) != null) {
                    break;
                }
            }
            if (missingInput != null) {
                starve(recipe, totals, need.starves());
            } else {
                DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, "Recipe {} COMPLETED for town {}",
                        recipe.getId(), town.getName());
                int batches = maxBatches <= 1 ? 1 : affordableBatches(recipe, maxBatches, heldWorkUnits);
                consumeAndProduce(recipe, totals, batches);
                batchesRun += batches;
                if (allocated) {
                    lastBatches.put(recipe.getId(), batches);
                }
            }
            totals.completed = true;
            progress = Math.max(0f, progress - cycleTime);
            clearRates(); // stock and batches changed: the next cycle's conditions see them
        }
        // Whole cycles that could not run are not banked
        if (CoarseStep.reached(progress, cycleTime)) {
            progress %= cycleTime;
        }

        recipeProgress.put(recipe.getId(), progress);

        if (totals.completed) {
            com.quackers29.businesscraft.api.ProductionTelemetry.get().recipeCompleted(
                    town, recipe.getId(), totals.outputUnits, totals.consumed, totals.produced);
            town.markDirty();
        }
        return batchesRun;
    }

    /** Judges a recipe against the town as it is now, by the same checks a step makes. Changes nothing. */
    public RecipeStatus getRecipeStatus(ProductionRecipe recipe) {
        recipe = activeTier(recipe);
        if (TOURISM_RECIPE_ID.equals(recipe.getId()) && !TouristConfig.get().enabled) {
            return RecipeStatus.of(RecipeState.SWITCHED_OFF);
        }
        if (town.getUpgrades().getModifier(recipe.getId()) <= 0) {
            return RecipeStatus.of(RecipeState.LOCKED);
        }
        if (isUpkeepExempt(recipe)) {
            return RecipeStatus.of(RecipeState.NOT_NEEDED);
        }
        Condition unmet = firstUnmetCondition(recipe);
        if (unmet != null) {
            return new RecipeStatus(RecipeState.UNMET_CONDITION, null, unmet);
        }
        String missingInput = findMissingInput(recipe);
        if (missingInput != null) {
            return com.quackers29.businesscraft.production.NeedsRegistry.isNeed(recipe.getId())
                    ? RecipeStatus.of(RecipeState.STARVING)
                    : new RecipeStatus(RecipeState.MISSING_INPUT, missingInput, null);
        }
        String blocked = outputBlockReason(recipe);
        if (blocked != null) {
            return new RecipeStatus(RecipeState.OUTPUT_BLOCKED, blocked, null);
        }
        if (ProductionConfig.get().labourAllocation && recipe.isBatchable() && !feedsShortUpkeep(recipe)) {
            if (isStocked(recipe)) {
                return RecipeStatus.of(RecipeState.STOCKED);
            }
            if (isCheaperToBuy(recipe)) {
                return RecipeStatus.of(RecipeState.CHEAPER_TO_BUY);
            }
        }
        return RecipeStatus.of(RecipeState.RUNNING);
    }

    /**
     * Real minutes one cycle takes in this town, upgrades and the server pace included. A locked
     * recipe is quoted at its unlock speed.
     */
    public float getCycleMinutes(ProductionRecipe recipe) {
        float modifier = town.getUpgrades().getModifier(recipe.getId());
        float minutes = modifier > 0.0001f ? getEffectiveCycleTime(recipe)
                : recipe.getBaseCycleTimeMinutes() / (float) ProductionConfig.get().speedMultiplier;
        return Math.max(minutes, CoarseStep.MINUTES / MAX_CYCLES_PER_STEP);
    }

    /** An amount from {@code productions.csv} worked out for this town as it is now, before recipe factors. */
    public float resolveAmount(ResourceAmount amount) {
        return resolveDynamicAmount(amount).amount();
    }

    /** One input of the recipe for this town now, after every {@code input:} factor (biome and research). */
    public float resolveInputAmount(ProductionRecipe recipe, ResourceAmount amount) {
        return resolveInput(recipe, amount).amount();
    }

    /** One output of the recipe for this town now, after every {@code output:} factor. */
    public float resolveOutputAmount(ProductionRecipe recipe, ResourceAmount amount) {
        return resolveOutput(recipe, amount).amount();
    }

    /** The first input the town cannot pay for one cycle, or null when it can pay them all. */
    private String findMissingInput(ProductionRecipe recipe) {
        return findMissingInput(recipe, 1, 0L);
    }

    /** The first input the town cannot pay for {@code batches} batches, leaving {@code heldWorkUnits} unspent. */
    private String findMissingInput(ProductionRecipe recipe, int batches, long heldWorkUnits) {
        for (ResourceAmount input : recipe.getInputs()) {
            ResolvedResource resolved = resolveInput(recipe, input);
            String resourceId = resolved.id();
            float required = resolved.amount() * batches;
            long available;

            if (resourceId.equals("pop")) {
                continue; // Population is handled by conditions
            } else if (resourceId.equals("wu")) {
                available = town.getWorkUnits() - heldWorkUnits;
            } else if (com.quackers29.businesscraft.economy.ResourceRegistry.get(resourceId) == null) {
                if (shouldLog)
                    LOGGER.warn("Recipe {} input resource type not found: {}", recipe.getId(), resourceId);
                return resourceId;
            } else {
                available = town.getResourceCount(resourceId);
            }

            if (available < required) {
                // A rounded product can exceed an exact whole stock by one float step. Recheck only
                // that boundary, leaving the production rates and fractional carry calculations alone.
                if (available > 0 && required == Math.nextUp((float) available)
                        && carry.peek(inputKey(recipe, resourceId), required) <= available) {
                    float factor = town.getUpgrades().recipeFactor(
                            com.quackers29.businesscraft.data.parsers.Effect.Verb.INPUT,
                            recipe.getId(), recipe.getGroup(), resourceId);
                    if (input.parsed.evaluateRequirement(variables) * factor * batches <= available) {
                        continue;
                    }
                }
                if (shouldLog)
                    DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                            "Recipe {} missing input: {} (Need {}, Have {})",
                            recipe.getId(), resourceId, required, available);
                return resourceId;
            }
        }
        return null;
    }

    /**
     * One need cycle the town could not pay: it uses whatever is left, and loses villagers when the need
     * starves ({@code unmet = starve}).
     */
    private void starve(ProductionRecipe recipe, StepTotals totals, boolean losesVillagers) {
        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                "STARVATION: Town {} missed {} cycle. No food available.", town.getName(), recipe.getId());

        for (ResourceAmount input : recipe.getInputs()) {
            String resourceId = resolveDynamicAmount(input).id();
            if (com.quackers29.businesscraft.economy.ResourceRegistry.get(resourceId) != null) {
                long available = town.getResourceCount(resourceId);
                if (available > 0) {
                    town.addResource(resourceId, -available); // Consume all
                    totals.consumed.merge(resourceId, available, Long::sum);
                }
            }
        }

        int lost = losesVillagers ? starvationLoss(recipe) : 0;
        if (lost > 0) {
            town.setPopulation((int) town.getPopulation() - lost);
            totals.produced.merge("pop", (long) -lost, Long::sum);
            totals.outputUnits -= lost;

            net.minecraft.server.level.ServerLevel level = com.quackers29.businesscraft.town.utils.TownNotificationUtils
                    .getLevelForTown(town);
            if (level != null) {
                net.minecraft.network.chat.Component message = net.minecraft.network.chat.Component
                        .literal(lost == 1 ? "WARNING: A villager has died of starvation!"
                                : "WARNING: " + lost + " villagers have died of starvation!")
                        .withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD);

                com.quackers29.businesscraft.town.utils.TownNotificationUtils.broadcastToTown(level, town, message);
            }
        }
    }

    /** Villagers a missed need cycle costs; never takes the town below the need's {@code min_pop}. */
    private int starvationLoss(ProductionRecipe recipe) {
        com.quackers29.businesscraft.production.NeedsRegistry.Need need =
                com.quackers29.businesscraft.production.NeedsRegistry.get(recipe.getId());
        int floor = need != null ? minPop(need) : ProductionConfig.get().minPopForUpkeep;
        int aboveThreshold = (int) town.getPopulation() - floor;
        return Math.max(0, Math.min(ProductionConfig.get().starvationPopulationLoss, aboveThreshold));
    }

    /**
     * Most batches, up to {@code max}, whose inputs the town can pay while leaving {@code heldWorkUnits} unspent,
     * and whose outputs fit; at least 1.
     */
    private int affordableBatches(ProductionRecipe recipe, int max, long heldWorkUnits) {
        for (int batches = max; batches > 1; batches--) {
            if (findMissingInput(recipe, batches, heldWorkUnits) == null
                    && outputBlockReason(recipe, batches) == null) {
                return batches;
            }
        }
        return 1;
    }

    private void consumeAndProduce(ProductionRecipe recipe, StepTotals totals, int batches) {
        // Consume Inputs
        for (ResourceAmount input : recipe.getInputs()) {
            ResolvedResource resolved = resolveInput(recipe, input);
            String resourceId = resolved.id();
            float amount = resolved.amount() * batches;

            if (input.resourceId.contains("*") || input.amountExpression.contains("*")) { // Log only dynamic
                                                                                          // consumption
                DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                        "DEBUG: Consuming {} for {}: Pop={}, Expr={}, Calc={}",
                        resourceId, recipe.getId(), town.getPopulation(), input.amountExpression, amount);
            }

            if (resourceId.equals("pop")) {
                // consuming pop?
                continue;
            } else if (resourceId.equals("wu")) {
                long taken = carry.take(inputKey(recipe, resourceId), amount);
                town.addWorkUnits(-taken);
                totals.consumed.merge(resourceId, taken, Long::sum);
                continue;
            }

            if (com.quackers29.businesscraft.economy.ResourceRegistry.get(resourceId) != null) {
                long taken = carry.take(inputKey(recipe, resourceId), amount);
                town.addResource(resourceId, -taken);
                totals.consumed.merge(resourceId, taken, Long::sum);
            }
        }

        // Produce Outputs
        for (ResourceAmount output : recipe.getOutputs()) {
            ResolvedResource resolved = resolveOutput(recipe, output);
            String resId = resolved.id();
            float amount = resolved.amount() * batches;
            boolean stat = !resId.equals("pop") && !resId.equals("tourist") && !resId.equals("wu")
                    && com.quackers29.businesscraft.economy.ResourceRegistry.get(resId) == null;
            // Stats keep their fraction as a modifier; everything else is counted in whole units
            long applied = stat ? (long) amount : carry.take(outputKey(recipe, resId), amount);

            if (resId.equals("wu")) {
                applied = Math.min(applied, workUnitRoom());
            }

            if (resId.equals("pop")) {
                int add = populationRoom(applied);
                applied = add;
                if (add > 0) {
                    town.setPopulation((int) town.getPopulation() + add);
                }
            } else if (resId.equals("tourist")) {
                town.addPendingTouristSpawns((int) applied);
            } else if (resId.equals("wu")) {
                town.addWorkUnits(applied);
            } else {
                if (com.quackers29.businesscraft.economy.ResourceRegistry.get(resId) != null) {
                    town.addResource(resId, applied);
                } else {
                    // Generic Stat Output (e.g. border, etc.)
                    // Use accumulateFlatModifier to safely add to the existing value
                    town.getUpgrades().accumulateFlatModifier(resId, amount);
                }
            }
            totals.produced.merge(resId, applied, Long::sum);
            totals.outputUnits += applied;
        }
    }

    /** The first unpayable input of each unlocked recipe. */
    public java.util.Set<String> getShortInputs() {
        java.util.Set<String> missing = new java.util.LinkedHashSet<>();
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            if (town.getUpgrades().getModifier(recipe.getId()) <= 0 || isUpkeepExempt(recipe))
                continue;
            String input = findMissingInput(recipe);
            if (input != null)
                missing.add(input);
        }
        return missing;
    }

    /** True when the recipe's conditions hold right now, whether or not it is unlocked. */
    public boolean meetsConditions(ProductionRecipe recipe) {
        return checkConditions(recipe);
    }

    private boolean checkConditions(ProductionRecipe recipe) {
        return firstUnmetCondition(recipe) == null;
    }

    /** The first condition holding this recipe back, or null when they all pass. */
    private Condition firstUnmetCondition(ProductionRecipe recipe) {
        for (Condition cond : recipe.getConditions()) {
            if (!holds(cond)) {
                return cond;
            }
        }
        return null;
    }

    /** True when the condition passes; an either-or condition passes when any of its alternatives does. */
    private boolean holds(Condition cond) {
        if (cond.isAnyOf()) {
            for (Condition alternative : cond.getAlternatives()) {
                if (holds(alternative)) {
                    return true;
                }
            }
            return false;
        }
        String target = cond.getTarget(); // "happiness", "pop"
        String op = cond.getOperator();
        String valStr = cond.getValue();

        float targetValue = 0f;
        if (target.equals("happiness"))
            targetValue = town.getHappiness();
        else if (target.equals("pop"))
            targetValue = town.getPopulation();
        else if (target.equals("crowding"))
            targetValue = crowdingRatio();
        else if (target.startsWith(Condition.RESERVE_PREFIX)) {
            // Hours of stock at the current use, against a number of hours
            String resource = target.substring(Condition.RESERVE_PREFIX.length());
            double hours = town.getReserves().reserveHours(resource);
            double wanted = Condition.reserveHours(valStr);
            return switch (op) {
                case ">" -> hours > wanted;
                case "<" -> hours < wanted;
                case ">=" -> hours >= wanted;
                case "<=" -> hours <= wanted;
                default -> Math.abs(hours - wanted) < 0.001;
            };
        }
        else if (target.equals("surplus")) {
            // General surplus condition: target="surplus", value="resource_id".
            // A recipe that is locked, missing inputs, or stalled at a full output
            // is not a surplus. The public rate methods stay theoretical.
            if (evaluatingSurplus) {
                return true;
            }
            boolean pass = hasSurplus(valStr);
            if (!pass)
                return false;
            return true;
        } else {
            if (com.quackers29.businesscraft.economy.ResourceRegistry.get(target) != null) {
                targetValue = town.getResourceCount(target);
            } else {
                // Not a known resource/pop/happiness/tourist.
                // Check against generic upgrade modifiers (stats like 'border')
                targetValue = town.getUpgrades().getModifier(target);
            }
        }

        float threshold = 0f;
        float cap = 0f;
        boolean useCap = false;

        // Determine if we need cap context
        if (valStr.equalsIgnoreCase("min") || valStr.equalsIgnoreCase("excess") || valStr.endsWith("%")
                || valStr.contains("pop_cap")) {
            useCap = true;
            if (target.equals("pop")) {
                cap = town.getUpgrades().getModifier("pop_cap");
            } else if (target.equals("happiness")) {
                cap = 100f; // Max happiness
            } else if (target.equals("wu")) {
                cap = town.getUpgrades().getModifier("wu_cap");
            } else {
                // Assume resource
                cap = town.getStorageCap(target);
            }
        }

        if (valStr.equalsIgnoreCase("min")) {
            threshold = (float) town.getReserves().buyTarget(target);
        } else if (valStr.equalsIgnoreCase("excess")) {
            threshold = (float) town.getReserves().sellTarget(target);
        } else if (valStr.endsWith("%")) {
            // e.g. 10%
            try {
                String pctStr = valStr.replace("%", "").trim();
                // If it was "95%pop_cap", old logic handles it. But here we simplify:
                // If pure percentage "10%", use derived cap.
                // If complex "95%pop_cap", existing logic handles pop_cap key in valStr.
                // My check `valStr.endsWith("%")` catches both if they end in %.
                // But "95%pop_cap" ends with "cap". "pop_cap" detection handles it.
                // Here we handle purely "10%".
                float pct = Float.parseFloat(pctStr);
                threshold = cap * (pct / 100.0f);
            } catch (NumberFormatException e) {
                LOGGER.warn("Invalid percentage condition: {}", valStr);
            }
        } else if (valStr.contains("pop_cap")) {
            // Legacy explicit "95%pop_cap"
            // ... (existing logic for explicit reference)
            float popCap = town.getUpgrades().getModifier("pop_cap");
            if (valStr.contains("%")) {
                String clean = valStr.replace("pop_cap", "").replace("%", "").trim();
                try {
                    float pct = Float.parseFloat(clean);
                    threshold = (pct / 100f) * popCap;
                } catch (NumberFormatException e) {
                }
            } else {
                threshold = popCap;
            }
        } else {
            try {
                threshold = Float.parseFloat(valStr);
            } catch (NumberFormatException e) {
                return true; // Skip invalid
            }
        }

        // Compare
        boolean pass = false;
        if (op.equals(">"))
            pass = targetValue > threshold;
        else if (op.equals("<"))
            pass = targetValue < threshold;
        else if (op.equals(">="))
            pass = targetValue >= threshold;
        else if (op.equals("<="))
            pass = targetValue <= threshold;
        else if (op.equals("="))
            pass = Math.abs(targetValue - threshold) < 0.001f;
        return pass;
    }

    public Map<String, Float> getRecipeProgress() {
        return java.util.Collections.unmodifiableMap(recipeProgress);
    }

    /** Output and input fractions waiting to become whole units. */
    public Map<String, Double> getRecipeCarry() {
        return carry.snapshot();
    }

    /** Replaces progress with stored data. */
    public void restore(Map<String, Float> storedProgress, Map<String, Double> storedCarry) {
        restore(storedProgress, storedCarry, Map.of());
    }

    /** Replaces progress, fractions and the latest batch allocation with stored data. */
    public void restore(Map<String, Float> storedProgress, Map<String, Double> storedCarry,
            Map<String, Integer> storedBatches) {
        recipeProgress.clear();
        recipeProgress.putAll(storedProgress);
        carry.restore(storedCarry);
        lastBatches.clear();
        lastBatches.putAll(storedBatches);
    }

    /**
     * Units per minute the unlocked recipes could make running every cycle at {@code max_batches}: what the town
     * can produce, not what its labour is given to.
     */
    public float getProductionCapacity(String resourceId) {
        float perMinute = 0f;
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            if (town.getUpgrades().getModifier(recipe.getId()) <= 0) {
                continue;
            }
            int batches = ProductionConfig.get().labourAllocation ? recipe.getMaxBatches() : 1;
            for (ResourceAmount output : recipe.getOutputs()) {
                float cycleTime = getEffectiveCycleTime(recipe);
                if (output.parsed.resourceId().equals(resourceId) && cycleTime > 0) {
                    perMinute += resolveOutput(recipe, output).amount() * batches / cycleTime;
                }
            }
        }
        return perMinute;
    }

    /**
     * Units per minute the town could make of a resource if it put its labour into it: every unlocked recipe that
     * makes it, at the batches the work units the town makes per cycle can pay for (up to {@code max_batches}).
     * A recipe that is locked, fails a condition or lacks a material other than work units counts nothing.
     */
    public double getRefillCapacity(String resourceId) {
        double wuPerMinute = getProductionRate("wu");
        double perMinute = 0;
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            float cycleTime = getEffectiveCycleTime(recipe);
            if (cycleTime <= 0 || !makesResource(recipe, resourceId)) {
                continue;
            }
            RecipeStatus status = getRecipeStatus(recipe);
            RecipeState state = status.state();
            if (state == RecipeState.LOCKED || state == RecipeState.SWITCHED_OFF
                    || state == RecipeState.UNMET_CONDITION) {
                continue;
            }
            double wuPerBatch = 0;
            boolean stuck = false;
            for (ResourceAmount input : recipe.getInputs()) {
                ResolvedResource r = resolveInput(recipe, input);
                if (r.id().equals("wu")) {
                    wuPerBatch += r.amount();
                } else if (com.quackers29.businesscraft.economy.ResourceRegistry.get(r.id()) != null
                        && town.getResourceCount(r.id()) < r.amount()) {
                    stuck = true; // short of a material: labour alone cannot refill
                }
            }
            if (stuck) {
                continue;
            }
            double batches = 1;
            if (ProductionConfig.get().labourAllocation && recipe.isBatchable()) {
                batches = wuPerBatch <= 0 ? recipe.getMaxBatches()
                        : Math.min(recipe.getMaxBatches(), wuPerMinute * cycleTime / wuPerBatch);
            }
            for (ResourceAmount output : recipe.getOutputs()) {
                if (output.parsed.resourceId().equals(resourceId)) {
                    perMinute += resolveOutput(recipe, output).amount() * batches / cycleTime;
                }
            }
        }
        return perMinute;
    }

    /**
     * Materials the town's stalled recipes lack and cannot make faster than it uses them, as negative amounts:
     * its stock minus the larger of one batch's need and its buy target. Work units, town stats and goods its own
     * production out-makes are left out: those stalls end by themselves.
     */
    public Map<String, Long> stalledMaterialWants() {
        Map<String, Long> wants = new java.util.TreeMap<>();
        com.quackers29.businesscraft.town.service.TownReserveService reserves = town.getReserves();
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            RecipeState state = getRecipeStatus(recipe).state();
            if (state != RecipeState.MISSING_INPUT && state != RecipeState.STARVING) {
                continue;
            }
            for (ResourceAmount input : recipe.getInputs()) {
                ResolvedResource r = resolveInput(recipe, input);
                String id = r.id();
                if (id.equals("wu") || com.quackers29.businesscraft.economy.ResourceRegistry.get(id) == null) {
                    continue;
                }
                long stock = town.getResourceCount(id);
                if (stock >= r.amount()) {
                    continue;
                }
                double net = getRefillCapacity(id) * com.quackers29.businesscraft.town.service.TownReserveService
                        .minutesPerHour() - reserves.usePerHour(id);
                if (net > 0) {
                    continue;
                }
                long needed = (long) Math.ceil(Math.max(r.amount(), reserves.buyTarget(id)));
                wants.merge(id, stock - needed, Math::min);
            }
        }
        return wants;
    }

    private static boolean makesResource(ProductionRecipe recipe, String resourceId) {
        for (ResourceAmount output : recipe.getOutputs()) {
            if (output.parsed.resourceId().equals(resourceId)) {
                return true;
            }
        }
        return false;
    }

    /** Units per minute the unlocked recipes would make if none of them stalled. */
    public float getProductionRate(String resourceId) {
        float perMinute = 0f;
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            // Check if unlocked
            if (town.getUpgrades().getModifier(recipe.getId()) <= 0)
                continue;

            // Check outputs for resource
            for (ResourceAmount output : recipe.getOutputs()) {
                if (output.parsed.resourceId().equals(resourceId)) {
                    float cycleTime = getEffectiveCycleTime(recipe);
                    if (cycleTime > 0) {
                        ResolvedResource resolvedAmt = resolveOutput(recipe, output);
                        perMinute += (resolvedAmt.amount() * rateBatches(recipe) / cycleTime);
                    }
                }
            }
        }
        return perMinute;
    }

    /** Units per minute the unlocked recipes would use if none of them stalled. */
    public float getConsumptionRate(String resourceId) {
        if (cachingRates) {
            if (consumptionCache == null) {
                consumptionCache = consumptionRates();
            }
            return consumptionCache.getOrDefault(resourceId, 0f);
        }
        return consumptionRates().getOrDefault(resourceId, 0f);
    }

    /** Use per minute of every resource the unlocked recipes take, in one pass. */
    private Map<String, Float> consumptionRates() {
        Map<String, Float> perMinute = new HashMap<>();
        for (ProductionRecipe listed : ProductionRegistry.getAll()) {
            if (town.getUpgrades().getModifier(listed.getId()) <= 0 || isUpkeepExempt(listed))
                continue;
            ProductionRecipe recipe = plannedRecipe(listed);
            for (ResourceAmount input : recipe.getInputs()) {
                ResolvedResource resolved = resolveInput(recipe, input);
                float amount = resolved.amount();
                if (amount > 0) {
                    float cycleTime = getEffectiveCycleTime(recipe);
                    if (cycleTime > 0) {
                        perMinute.merge(resolved.id(), amount * rateBatches(recipe) / cycleTime, Float::sum);
                    }
                }
            }
        }
        return perMinute;
    }

    public Map<String, Float> getActiveRecipes() {
        Map<String, Float> percentages = new HashMap<>();
        for (Map.Entry<String, Float> entry : recipeProgress.entrySet()) {
            String id = entry.getKey();
            float current = entry.getValue();
            ProductionRecipe recipe = ProductionRegistry.get(id);
            if (recipe != null) {
                float effective = getEffectiveCycleTime(recipe);
                percentages.put(id, current / effective);
            } else {
                percentages.put(id, 0f);
            }
        }
        return percentages;
    }

    /**
     * Happiness from needs ({@code needs.csv}). A need counts once population reaches its {@code min_pop}: each
     * tier is worth {@code unmet + (happiness - unmet) x share}, where share is the town's stock of the tier's
     * resource against its buy target (1 at or above it), and the need gives its best tier. Taxes cost
     * {@code production.taxHappinessPenalty}. Upgrades and visitors add on top ({@link Town#getHappiness}).
     */
    private void updateHappiness() {
        if (com.quackers29.businesscraft.production.NeedsRegistry.getAll().isEmpty()) {
            return; // nothing to judge it by
        }
        float baseHappiness = 0f;
        for (com.quackers29.businesscraft.production.NeedsRegistry.Need need
                : com.quackers29.businesscraft.production.NeedsRegistry.getAll()) {
            if (town.getPopulation() < minPop(need)) {
                continue;
            }
            float unmet = need.unmetHappiness();
            float best = unmet;
            for (com.quackers29.businesscraft.production.NeedsRegistry.Tier tier : need.tiers()) {
                String id = tier.resourceId();
                float current = town.getResourceCount(id);
                float target = (float) Math.max(1.0, town.getReserves().buyTarget(id));
                float share = Math.min(1f, current / target);
                best = Math.max(best, unmet + (tier.happiness() - unmet) * share);
            }
            baseHappiness += best;
        }
        // Tax collectors are not welcome
        ProductionRecipe taxes = ProductionRegistry.get(TAX_RECIPE_ID);
        if (taxes != null && town.getUpgrades().getModifier(TAX_RECIPE_ID) > 0f) {
            baseHappiness -= (float) ProductionConfig.get().taxHappinessPenalty;
        }

        town.setHappiness(baseHappiness);
    }

    private float getEffectiveCycleTime(ProductionRecipe recipe) {
        float baseTime = recipe.getBaseCycleTimeMinutes();
        float modifier = town.getUpgrades().getModifier(recipe.getId());

        // Modifier acts as speed multiplier.
        // 1.0 = Base Speed
        // 2.0 = Double Speed (Half Time)
        // The global pace dial multiplies on top.
        if (modifier <= 0.0001f)
            return Float.MAX_VALUE; // Effectively stopped

        return baseTime / (modifier * (float) ProductionConfig.get().speedMultiplier);
    }

    /**
     * How many people this output may add without passing {@code pop_cap}.
     * A cap of 0 or less means the CSV did not set one, so the output is not clamped.
     */
    private static String inputKey(ProductionRecipe recipe, String resourceId) {
        return recipe.getId() + "|in|" + resourceId;
    }

    private static String outputKey(ProductionRecipe recipe, String resourceId) {
        return recipe.getId() + "|out|" + resourceId;
    }

    private long workUnitRoom() {
        return Math.max(0L, (long) town.getUpgrades().getModifier("wu_cap") - town.getWorkUnits());
    }

    private int populationRoom(float amount) {
        int add = (int) amount;
        if (add <= 0) {
            return 0;
        }
        float cap = town.getUpgrades().getModifier("pop_cap");
        if (cap <= 0f) {
            return add;
        }
        int room = (int) Math.floor(cap) - (int) town.getPopulation();
        if (room <= 0) {
            return 0;
        }
        return Math.min(add, room);
    }

    /**
     * False when an output cannot be applied: population already at {@code pop_cap},
     * tourist or work-unit cap full, storage full, or tourist spawning switched off.
     * A {@code pop_cap} of 0 is "no cap in the data", not a cap of zero people.
     */
    private boolean outputsHaveRoom(ProductionRecipe recipe) {
        return outputBlockReason(recipe) == null;
    }

    /**
     * Why this recipe cannot apply an output, or null when every output fits.
     * A {@code pop_cap} of 0 is "no cap in the data", not a cap of zero people.
     */
    private String outputBlockReason(ProductionRecipe recipe) {
        return outputBlockReason(recipe, 1);
    }

    /** Why {@code batches} batches of the recipe's outputs would not fit, or null when they do. */
    private String outputBlockReason(ProductionRecipe recipe, int batches) {
        for (ResourceAmount output : recipe.getOutputs()) {
            ResolvedResource resolved = resolveOutput(recipe, output);
            String resId = resolved.id();
            float amount = resolved.amount() * batches;

            if (resId.equals("pop")) {
                float cap = town.getUpgrades().getModifier("pop_cap");
                if (cap > 0f && town.getPopulation() >= (int) Math.floor(cap)) {
                    return "output_full:pop";
                }
                continue;
            }

            if (resId.equals("border")) {
                if (!town.getUpgrades().canGrowBorderBy(amount)) {
                    return "border_blocked";
                }
                continue;
            }

            // Items, tourists and work units arrive in whole units, remainder included.
            // Non-item outputs first: tourist/wu are not in ResourceRegistry.
            float incoming = Math.max(amount, carry.peek(outputKey(recipe, resId), amount));
            boolean fits;
            if (resId.equals("tourist")) {
                if (!town.isTouristSpawningEnabled()) {
                    return "spawning_disabled";
                }
                fits = town.getTouristCount() + town.getPendingTouristSpawns() + incoming <= town.getStorageCap(resId);
            } else if (resId.equals("wu")) {
                // A big town makes more in one cycle than the cap holds, so any room is enough
                fits = workUnitRoom() > 0;
            } else if (com.quackers29.businesscraft.economy.ResourceRegistry.get(resId) != null) {
                fits = town.getStockService().fits(resId, incoming, town.getInTransitResourceCount(resId));
            } else {
                // Stat output (border, happiness, etc.) — no inventory stall
                continue;
            }

            if (!fits) {
                return "output_full:" + resId;
            }
        }
        return null;
    }

    /**
     * A recipe counts toward a surplus when it is unlocked, its conditions pass, and its
     * output still fits. A recipe stalled on a full barn is not a surplus. Missing inputs
     * are ignored here, matching the rate methods: the check is about room to run, not
     * whether the stock has already moved this tick.
     */
    private boolean countsTowardSurplus(ProductionRecipe recipe) {
        if (town.getUpgrades().getModifier(recipe.getId()) <= 0f || isUpkeepExempt(recipe)) {
            return false;
        }
        if (!checkConditions(recipe)) {
            return false;
        }
        return outputsHaveRoom(recipe);
    }

    /** Worked out on the first ask in a step and reused until the step ends. */
    private boolean hasSurplus(String resourceId) {
        Boolean known = surplusCache == null ? null : surplusCache.get(resourceId);
        if (known != null) {
            return known;
        }
        boolean surplus;
        evaluatingSurplus = true;
        try {
            surplus = runnableRate(resourceId, true) > runnableRate(resourceId, false);
        } finally {
            evaluatingSurplus = false;
        }
        if (surplusCache != null) {
            surplusCache.put(resourceId, surplus);
        }
        return surplus;
    }

    private float runnableRate(String resourceId, boolean production) {
        float total = 0f;
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            if (!countsTowardSurplus(recipe)) {
                continue;
            }
            java.util.List<com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount> amounts = production
                    ? recipe.getOutputs()
                    : recipe.getInputs();
            for (com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount amount : amounts) {
                ResolvedResource resolved = production ? resolveOutput(recipe, amount) : resolveInput(recipe, amount);
                if (!resolved.id().equals(resourceId) || resolved.amount() <= 0f) {
                    continue;
                }
                float cycleTime = getEffectiveCycleTime(recipe);
                if (cycleTime > 0f && cycleTime < Float.MAX_VALUE) {
                    total += resolved.amount() * rateBatches(recipe) / cycleTime;
                }
            }
        }
        return total;
    }

    /**
     * Current population density divided by the town's starting density.
     * Above 1 the town is more crowded than the biome kit it started as
     * (the configured default pop when no kit matches) at the configured base
     * border radius.
     * The comparison threshold lives in the recipe, for example {@code crowding:>1}.
     */
    private float crowdingRatio() {
        float startPop = GeneralConfig.get().defaultStartingPopulation;
        float startBorder = GeneralConfig.get().defaultBorderRadius;
        com.quackers29.businesscraft.world.BiomeRegistry.BiomeKit kit = com.quackers29.businesscraft.world.BiomeRegistry
                .findExactKit(town.getBiome(), town.getBiomeVariant());
        if (kit != null && kit.startingValues != null) {
            if (kit.startingValues.containsKey("pop")) {
                startPop = kit.startingValues.get("pop");
            }
        }
        if (startPop < 1f) {
            startPop = 1f;
        }
        if (startBorder < 1f) {
            startBorder = 1f;
        }

        double baseline = startPop / (startBorder * startBorder);
        float currentBorder = town.getBoundaryRadius();
        if (currentBorder < 1f) {
            currentBorder = 1f;
        }
        double current = town.getPopulation() / (currentBorder * currentBorder);
        if (baseline <= 0d) {
            return 0f;
        }
        return (float) (current / baseline);
    }
}
