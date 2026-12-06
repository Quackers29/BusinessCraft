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
    /**
     * Food upkeep recipe id in productions.csv. A town that cannot pay it starves, and towns at or
     * below {@code production.minPopForUpkeep} do not run it.
     */
    public static final String UPKEEP_RECIPE_ID = "population_maintenance";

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
        OUTPUT_BLOCKED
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

        if (shouldLog)
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                    "TownProductionComponent step - Town: {}, Upgrades: {}",
                    town.getName(), town.getUpgrades().getUnlockedNodes());

        updateHappiness();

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

            processRecipe(recipe);
        }
        surplusCache = null;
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
        processRecipe(recipe);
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

    /** True for the food upkeep recipe in a town too small to owe any. */
    private boolean isUpkeepExempt(ProductionRecipe recipe) {
        return UPKEEP_RECIPE_ID.equals(recipe.getId())
                && town.getPopulation() <= ProductionConfig.get().minPopForUpkeep;
    }

    private void processRecipe(ProductionRecipe recipe) {
        if (isUpkeepExempt(recipe)) {
            recipeProgress.put(recipe.getId(), 0f);
            transitionStall(recipe.getId(), null);
            return;
        }

        // Check conditions
        Condition unmet = firstUnmetCondition(recipe);
        if (unmet != null) {
            recipeProgress.put(recipe.getId(), 0f);
            // Names the condition, so a log can tell which one held the recipe back.
            transitionStall(recipe.getId(), "condition:" + unmet);
            return;
        }

        float effectiveTime = getEffectiveCycleTime(recipe);
        boolean upkeep = UPKEEP_RECIPE_ID.equals(recipe.getId());
        String missingInput = findMissingInput(recipe);

        // A town that cannot pay upkeep still advances it, and starves when the cycle ends
        if (missingInput != null && !upkeep) {
            recipeProgress.put(recipe.getId(), 0f);
            transitionStall(recipe.getId(), "missing_input:" + missingInput);
            return;
        }

        // Check Space for Outputs (Stalling logic)
        if (missingInput == null) {
            String blocked = outputBlockReason(recipe);
            if (blocked != null) {
                if (shouldLog)
                    DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                            "Recipe {} stalled: {}", recipe.getId(), blocked);
                transitionStall(recipe.getId(), blocked);
                return; // Stall, keeping progress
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
        for (int cycles = 0; cycles < MAX_CYCLES_PER_STEP && CoarseStep.reached(progress, cycleTime); cycles++) {
            if (cycles > 0) {
                if (isUpkeepExempt(recipe) || !checkConditions(recipe)) {
                    break;
                }
                missingInput = findMissingInput(recipe);
                if (missingInput != null ? !upkeep : outputBlockReason(recipe) != null) {
                    break;
                }
            }
            if (missingInput != null) {
                starve(recipe, totals);
            } else {
                DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, "Recipe {} COMPLETED for town {}",
                        recipe.getId(), town.getName());
                consumeAndProduce(recipe, totals);
            }
            totals.completed = true;
            progress = Math.max(0f, progress - cycleTime);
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
    }

    /** Judges a recipe against the town as it is now, by the same checks a step makes. Changes nothing. */
    public RecipeStatus getRecipeStatus(ProductionRecipe recipe) {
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
            return UPKEEP_RECIPE_ID.equals(recipe.getId()) ? RecipeStatus.of(RecipeState.STARVING)
                    : new RecipeStatus(RecipeState.MISSING_INPUT, missingInput, null);
        }
        String blocked = outputBlockReason(recipe);
        return blocked != null ? new RecipeStatus(RecipeState.OUTPUT_BLOCKED, blocked, null)
                : RecipeStatus.of(RecipeState.RUNNING);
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
        for (ResourceAmount input : recipe.getInputs()) {
            ResolvedResource resolved = resolveInput(recipe, input);
            String resourceId = resolved.id();
            float required = resolved.amount();
            long available;

            if (resourceId.equals("pop")) {
                continue; // Population is handled by conditions
            } else if (resourceId.equals("wu")) {
                available = town.getWorkUnits();
            } else if (com.quackers29.businesscraft.economy.ResourceRegistry.get(resourceId) == null) {
                if (shouldLog)
                    LOGGER.warn("Recipe {} input resource type not found: {}", recipe.getId(), resourceId);
                return resourceId;
            } else {
                available = town.getResourceCount(resourceId);
            }

            if (available < required) {
                if (shouldLog)
                    DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                            "Recipe {} missing input: {} (Need {}, Have {})",
                            recipe.getId(), resourceId, required, available);
                return resourceId;
            }
        }
        return null;
    }

    /** One upkeep cycle the town could not pay: it loses villagers and eats whatever is left. */
    private void starve(ProductionRecipe recipe, StepTotals totals) {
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

        int lost = starvationLoss();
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

    /** Villagers a missed food cycle costs; never takes the town below the upkeep threshold. */
    private int starvationLoss() {
        int aboveThreshold = (int) town.getPopulation() - ProductionConfig.get().minPopForUpkeep;
        return Math.max(0, Math.min(ProductionConfig.get().starvationPopulationLoss, aboveThreshold));
    }

    private void consumeAndProduce(ProductionRecipe recipe, StepTotals totals) {
        // Consume Inputs
        for (ResourceAmount input : recipe.getInputs()) {
            ResolvedResource resolved = resolveInput(recipe, input);
            String resourceId = resolved.id();
            float amount = resolved.amount();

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
            float amount = resolved.amount();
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
        recipeProgress.clear();
        recipeProgress.putAll(storedProgress);
        carry.restore(storedCarry);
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
                        perMinute += (resolvedAmt.amount() / cycleTime);
                    }
                }
            }
        }
        return perMinute;
    }

    /** Units per minute the unlocked recipes would use if none of them stalled. */
    public float getConsumptionRate(String resourceId) {
        float perMinute = 0f;
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            // Check if unlocked
            if (town.getUpgrades().getModifier(recipe.getId()) <= 0 || isUpkeepExempt(recipe))
                continue;

            // Check inputs for resource
            for (ResourceAmount input : recipe.getInputs()) {
                float amount = 0f;
                // Resolve dynamic input
                ResolvedResource resolved = resolveInput(recipe, input);

                // Check direct match
                if (resolved.id().equals(resourceId)) {
                    amount = resolved.amount();
                }

                if (amount > 0) {
                    float cycleTime = getEffectiveCycleTime(recipe);
                    if (cycleTime > 0) {
                        perMinute += (amount / cycleTime);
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

    private void updateHappiness() {
        String foodId = "food";
        if (com.quackers29.businesscraft.economy.ResourceRegistry.get(foodId) == null) {
            return;
        }
        float current = town.getResourceCount(foodId);
        // Full food happiness once the food reserve reaches the buy target
        float target = (float) Math.max(1.0, town.getReserves().buyTarget(foodId));
        float maxBase = (float) ProductionConfig.get().foodHappiness;
        float baseHappiness = Math.min(maxBase, current / target * maxBase);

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
        for (ResourceAmount output : recipe.getOutputs()) {
            ResolvedResource resolved = resolveOutput(recipe, output);
            String resId = resolved.id();
            float amount = resolved.amount();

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
                    total += resolved.amount() / cycleTime;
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
