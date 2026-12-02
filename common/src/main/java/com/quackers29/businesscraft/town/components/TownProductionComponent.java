package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.data.parsers.Condition;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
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

    private final Town town;
    private final Map<String, Float> recipeProgress = new HashMap<>(); // recipeId -> days accumulated
    private final FractionalCarry carry = new FractionalCarry();
    /** Last stall reason per recipe. In memory only; a reload logs the stall once. */
    private final Map<String, String> stallState = new HashMap<>();

    public TownProductionComponent(Town town) {
        this.town = town;
    }

    private record ResolvedResource(String id, float amount) {
    }

    private ResolvedResource resolveDynamicAmount(String rawId, String expression) {
        String finalId = rawId;
        String finalExpr = expression;

        // Backward compatibility for pop* prefix in ID
        if (finalId.startsWith("pop*")) {
            finalId = finalId.substring(4);
            finalExpr = finalExpr + "*pop";
        } else if (finalId.endsWith("*pop")) {
            finalId = finalId.substring(0, finalId.length() - 4);
            finalExpr = finalExpr + "*pop";
        }

        float value = evaluateExpression(finalExpr);
        return new ResolvedResource(finalId, value);
    }

    private float evaluateExpression(String expr) {
        if (expr == null || expr.isEmpty())
            return 0f;

        float result = 1.0f;
        String[] parts = expr.split("\\*");

        for (String part : parts) {
            part = part.trim();
            if (part.isEmpty())
                continue;

            if (part.equalsIgnoreCase("pop")) {
                result *= town.getPopulation();
            } else if (part.equalsIgnoreCase("happiness")) {
                result *= town.getHappiness();
            } else {
                try {
                    result *= Float.parseFloat(part);
                } catch (NumberFormatException e) {
                    if (part.equalsIgnoreCase("wu")) {
                        result *= town.getWorkUnits();
                    } else {
                        // Try as upgrade modifier (e.g. storage_cap_all)
                        float mod = town.getUpgrades().getModifier(part);
                        // If modifier not found, getModifier returns 0.
                        // This is acceptable behavior for unknown variables (multiplier becomes 0).
                        result *= mod;
                    }
                }
            }
        }
        return result;
    }

    private int tickCounter = 0;
    /** Set while a surplus check is adding up recipes, so a nested surplus condition cannot recurse. */
    private boolean evaluatingSurplus = false;

    @Override
    public void tick() {
        // Iterate all registered recipes
        // ... comments ...

        tickCounter++;
        boolean shouldLog = (tickCounter % 100 == 0);

        if (shouldLog)
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                    "TownProductionComponent.tick() - Town: {}, Upgrades: {}",
                    town.getName(), town.getUpgrades().getUnlockedNodes());

        if (tickCounter % 20 == 0) {
            updateHappiness();
        }

        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            // Tourism is owned by the tourist system — see tickTourismRecipe()
            if (TOURISM_RECIPE_ID.equals(recipe.getId())) {
                continue;
            }

            if (recipe.getId().equals("population_maintenance") && shouldLog) {
                DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                        "DEBUG: population_maintenance check - Modifier: {}, Unlocked: {}",
                        town.getUpgrades().getModifier(recipe.getId()),
                        town.getUpgrades().getModifier(recipe.getId()) > 0);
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
    }

    /**
     * Advances the tourism production recipe when the tourist system is enabled.
     * Uses the same processRecipe path as economy recipes (cycle time, inputs,
     * conditions, tourist_cap stall) so server owners tune tourism via productions.csv.
     * Must not be called from {@link #tick()} — that loop skips this recipe id.
     */
    public void tickTourismRecipe() {
        ProductionRecipe recipe = ProductionRegistry.get(TOURISM_RECIPE_ID);
        if (recipe == null) {
            return;
        }
        if (town.getUpgrades().getModifier(TOURISM_RECIPE_ID) <= 0) {
            return;
        }
        processRecipe(recipe);
    }

    private void transitionStall(String recipeId, String reason) {
        String previous = stallState.get(recipeId);
        if (reason == null) {
            if (previous != null) {
                stallState.remove(recipeId);
                com.quackers29.businesscraft.debug.production.ProductionEvents.recipeStall(
                        town, recipeId, previous, null);
            }
            return;
        }
        if (reason.equals(previous)) {
            return;
        }
        stallState.put(recipeId, reason);
        com.quackers29.businesscraft.debug.production.ProductionEvents.recipeStall(
                town, recipeId, previous, reason);
    }

    private void processRecipe(ProductionRecipe recipe) {
        boolean shouldLog = (tickCounter % 100 == 0);

        // Check conditions
        if (!checkConditions(recipe)) {
            recipeProgress.put(recipe.getId(), 0f);
            transitionStall(recipe.getId(), "conditions");
            return;
        }

        // Calculate Cycle Time
        float effectiveTime = getEffectiveCycleTime(recipe);

        // Calculate Inputs Required
        // Input logic? Plan: "prod_id-input (% on resource inputs)"
        // Assuming strict "no scaling" for now to keep it simple, or just check stocks.

        // Check Stocks for Inputs
        boolean hasInputs = true;
        String missingInput = null;
        for (ResourceAmount input : recipe.getInputs()) {
            ResolvedResource resolved = resolveDynamicAmount(input.resourceId, input.amountExpression);
            String resourceId = resolved.id();
            float required = resolved.amount();

            if (resourceId.equals("pop")) {
                // Population check? assumed fine or handled by conditions
            } else if (resourceId.equals("wu")) {
                if (town.getWorkUnits() < required) {
                    if (shouldLog)
                        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                                "Recipe {} missing input: {} (Need {}, Have {})",
                                recipe.getId(), resourceId, required, town.getWorkUnits());
                    hasInputs = false;
                    missingInput = resourceId;
                    break;
                }
            } else {
                // Resolve resourceId to Item
                com.quackers29.businesscraft.economy.ResourceType type = com.quackers29.businesscraft.economy.ResourceRegistry
                        .get(resourceId);
                if (type == null) {
                    if (shouldLog)
                        LOGGER.warn("Recipe {} input resource type not found: {}", recipe.getId(), resourceId);
                    hasInputs = false;
                    missingInput = resourceId;
                    break;
                }

                net.minecraft.world.item.Item item = com.quackers29.businesscraft.api.PlatformAccess.getRegistry()
                        .getItem(type.getMcItemId());
                if (item == null) {
                    if (shouldLog)
                        LOGGER.warn("Recipe {} input item not found for type: {}", recipe.getId(), resourceId);
                    hasInputs = false;
                    missingInput = resourceId;
                    break;
                }

                if (town.getResourceCount(item) < required) {
                    if (shouldLog)
                        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                                "Recipe {} missing input: {} (Need {}, Have {})",
                                recipe.getId(), resourceId, required, town.getResourceCount(item));
                    hasInputs = false;
                    missingInput = resourceId;
                    break;
                }
            }
        }

        if (!hasInputs) {
            if (recipe.getId().equals("population_maintenance")) {
                transitionStall(recipe.getId(), null);
                // Starvation Logic: Advance progress anyway
                float currentProgress = recipeProgress.getOrDefault(recipe.getId(), 0f);
                float tickIncrement = 1.0f / 1200.0f;
                currentProgress += tickIncrement;

                if (currentProgress >= effectiveTime) {
                    DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                            "STARVATION: Town {} missed {} cycle. No food available.", town.getName(),
                            recipe.getId());

                    Map<String, Long> consumed = new java.util.LinkedHashMap<>();
                    Map<String, Long> produced = new java.util.LinkedHashMap<>();
                    if (town.getPopulation() > 0) {
                        town.setPopulation((int) (town.getPopulation() - 1L));
                        produced.put("pop", -1L);

                        // Notification
                        net.minecraft.server.level.ServerLevel level = com.quackers29.businesscraft.town.utils.TownNotificationUtils
                                .getLevelForTown(town);
                        if (level != null) {
                            net.minecraft.network.chat.Component message = net.minecraft.network.chat.Component
                                    .literal("WARNING: A villager has died of starvation!")
                                    .withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD);

                            com.quackers29.businesscraft.town.utils.TownNotificationUtils.broadcastToTown(level, town,
                                    message);
                        }
                    }

                    // Partial Consumption Logic
                    for (ResourceAmount input : recipe.getInputs()) {
                        ResolvedResource resolved = resolveDynamicAmount(input.resourceId, input.amountExpression);
                        String resourceId = resolved.id();
                        com.quackers29.businesscraft.economy.ResourceType type = com.quackers29.businesscraft.economy.ResourceRegistry
                                .get(resourceId);
                        if (type != null) {
                            net.minecraft.world.item.Item item = com.quackers29.businesscraft.api.PlatformAccess
                                    .getRegistry().getItem(type.getMcItemId());
                            if (item != null) {
                                long available = town.getResourceCount(item);
                                if (available > 0) {
                                    town.addResource(item, -available); // Consume all
                                    consumed.merge(resourceId, available, Long::sum);
                                    DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                                            "STARVATION: Consumed remaining partial stack of {} {}", available,
                                            resourceId);
                                }
                            }
                        }
                    }

                    com.quackers29.businesscraft.debug.production.ProductionEvents.recipeCompleted(
                            town, recipe.getId(), produced.values().stream().mapToLong(Long::longValue).sum(),
                            consumed, produced);
                    currentProgress = 0f;
                    town.markDirty();
                }
                recipeProgress.put(recipe.getId(), currentProgress);
            } else {
                recipeProgress.put(recipe.getId(), 0f);
                transitionStall(recipe.getId(),
                        "missing_input:" + (missingInput == null ? "unknown" : missingInput));
            }
            return;
        }

        // Check Space for Outputs (Stalling logic)
        String blocked = outputBlockReason(recipe);
        if (blocked != null) {
            if (shouldLog)
                DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                        "Recipe {} stalled: {}", recipe.getId(), blocked);
            float currentProgress = recipeProgress.getOrDefault(recipe.getId(), 0f);
            recipeProgress.put(recipe.getId(), currentProgress);
            transitionStall(recipe.getId(), blocked);
            return; // Stall
        }

        // Advance Progress
        transitionStall(recipe.getId(), null);
        float currentProgress = recipeProgress.getOrDefault(recipe.getId(), 0f);
        float tickIncrement = 1.0f / 1200.0f;

        currentProgress += tickIncrement;

        if (shouldLog)
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, "Recipe {} progress: {}/{}", recipe.getId(),
                    currentProgress, effectiveTime);

        if (currentProgress >= effectiveTime) {
            // Complete Recipe
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, "Recipe {} COMPLETED for town {}", recipe.getId(),
                    town.getName());
            currentProgress = 0f;
            consumeAndProduce(recipe);
        }

        recipeProgress.put(recipe.getId(), currentProgress);
    }

    private void consumeAndProduce(ProductionRecipe recipe) {
        Map<String, Long> consumed = new java.util.LinkedHashMap<>();
        Map<String, Long> produced = new java.util.LinkedHashMap<>();
        // Consume Inputs
        for (ResourceAmount input : recipe.getInputs()) {
            ResolvedResource resolved = resolveDynamicAmount(input.resourceId, input.amountExpression);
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
                consumed.merge(resourceId, taken, Long::sum);
                continue;
            }

            com.quackers29.businesscraft.economy.ResourceType type = com.quackers29.businesscraft.economy.ResourceRegistry
                    .get(resourceId);
            if (type != null) {
                net.minecraft.world.item.Item item = com.quackers29.businesscraft.api.PlatformAccess.getRegistry()
                        .getItem(type.getMcItemId());
                if (item != null) {
                    long taken = carry.take(inputKey(recipe, resourceId), amount);
                    town.addResource(item, -taken);
                    consumed.merge(resourceId, taken, Long::sum);
                }
            }
        }

        // Produce Outputs
        long outputUnits = 0L;
        for (ResourceAmount output : recipe.getOutputs()) {
            ResolvedResource resolved = resolveDynamicAmount(output.resourceId, output.amountExpression);
            String resId = resolved.id();
            float amount = resolved.amount();
            boolean stat = !resId.equals("pop") && !resId.equals("tourist") && !resId.equals("wu")
                    && com.quackers29.businesscraft.economy.ResourceRegistry.get(resId) == null;
            // Stats keep their fraction as a modifier; everything else is counted in whole units
            long applied = stat ? (long) amount : carry.take(outputKey(recipe, resId), amount);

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
                com.quackers29.businesscraft.economy.ResourceType type = com.quackers29.businesscraft.economy.ResourceRegistry
                        .get(resId);
                if (type != null) {
                    net.minecraft.world.item.Item item = com.quackers29.businesscraft.api.PlatformAccess.getRegistry()
                            .getItem(type.getMcItemId());
                    if (item != null) {
                        town.addResource(item, applied);
                    }
                } else {
                    // Generic Stat Output (e.g. border, etc.)
                    // Use accumulateFlatModifier to safely add to the existing value
                    town.getUpgrades().accumulateFlatModifier(resId, amount);
                }
            }
            produced.merge(resId, applied, Long::sum);
            outputUnits += applied;
        }

        com.quackers29.businesscraft.debug.production.ProductionEvents.recipeCompleted(
                town, recipe.getId(), outputUnits, consumed, produced);
        town.markDirty();
    }

    private boolean checkConditions(ProductionRecipe recipe) {
        for (Condition cond : recipe.getConditions()) {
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
            else if (target.equals("surplus")) {
                // General surplus condition: target="surplus", value="resource_id".
                // A recipe that is locked, missing inputs, or stalled at a full output
                // is not a surplus. The public rate methods stay theoretical.
                if (evaluatingSurplus) {
                    continue;
                }
                String resourceId = valStr;
                boolean pass;
                evaluatingSurplus = true;
                try {
                    float prod = runnableRate(resourceId, true);
                    float cons = runnableRate(resourceId, false);
                    pass = prod > cons;
                } finally {
                    evaluatingSurplus = false;
                }
                if (!pass)
                    return false;
                continue;
            } else {
                // Check if it's a resource
                com.quackers29.businesscraft.economy.ResourceType type = com.quackers29.businesscraft.economy.ResourceRegistry
                        .get(target);

                if (type != null) {
                    net.minecraft.world.item.Item item = com.quackers29.businesscraft.api.PlatformAccess.getRegistry()
                            .getItem(type.getMcItemId());
                    if (item != null) {
                        targetValue = town.getResourceCount(item);
                    } else {
                        continue; // Invalid item mapping
                    }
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
                    cap = town.getTrading().getStorageCap(target);
                }
            }

            if (valStr.equalsIgnoreCase("min")) {
                float minPct = com.quackers29.businesscraft.config.ConfigLoader.minStockPercent / 100.0f;
                threshold = cap * minPct;
            } else if (valStr.equalsIgnoreCase("excess")) {
                float excessPct = com.quackers29.businesscraft.config.ConfigLoader.excessStockPercent / 100.0f;
                threshold = cap * excessPct;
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
                    continue; // Skip invalid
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

            if (!pass)
                return false;
        }
        return true;
    }

    @Override
    public void save(CompoundTag tag) {
        CompoundTag progressTag = new CompoundTag();
        recipeProgress.forEach(progressTag::putFloat);
        tag.put("recipeProgress", progressTag);
        tag.put("recipeCarry", carry.save());
    }

    @Override
    public void load(CompoundTag tag) {
        recipeProgress.clear();
        carry.load(tag.getCompound("recipeCarry"));
        if (tag.contains("recipeProgress")) {
            CompoundTag progressTag = tag.getCompound("recipeProgress");
            progressTag.getAllKeys().forEach(key -> recipeProgress.put(key, progressTag.getFloat(key)));
        }
    }

    public float getProductionRate(String resourceId) {
        float totalPerDay = 0f;
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            // Check if unlocked
            if (town.getUpgrades().getModifier(recipe.getId()) <= 0)
                continue;

            // Check outputs for resource
            for (ResourceAmount output : recipe.getOutputs()) {
                ResolvedResource resolvedIndex = resolveDynamicAmount(output.resourceId, "0"); // Only ID matters here
                if (resolvedIndex.id().equals(resourceId)) {
                    float cycleTime = getEffectiveCycleTime(recipe);
                    if (cycleTime > 0) {
                        ResolvedResource resolvedAmt = resolveDynamicAmount(output.resourceId, output.amountExpression);
                        totalPerDay += (resolvedAmt.amount() / cycleTime);
                    }
                }
            }
        }
        return totalPerDay;
    }

    public float getConsumptionRate(String resourceId) {
        float totalPerDay = 0f;
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            // Check if unlocked
            if (town.getUpgrades().getModifier(recipe.getId()) <= 0)
                continue;

            // Check inputs for resource
            for (ResourceAmount input : recipe.getInputs()) {
                float amount = 0f;
                // Resolve dynamic input
                ResolvedResource resolved = resolveDynamicAmount(input.resourceId, input.amountExpression);

                // Check direct match
                if (resolved.id().equals(resourceId)) {
                    amount = resolved.amount();
                }

                if (amount > 0) {
                    float cycleTime = getEffectiveCycleTime(recipe);
                    if (cycleTime > 0) {
                        totalPerDay += (amount / cycleTime);
                    }
                }
            }
        }
        return totalPerDay;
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
        com.quackers29.businesscraft.economy.ResourceType type = com.quackers29.businesscraft.economy.ResourceRegistry
                .get(foodId);
        if (type != null) {
            net.minecraft.world.item.Item item = com.quackers29.businesscraft.api.PlatformAccess.getRegistry()
                    .getItem(type.getMcItemId());
            if (item != null) {
                float current = town.getResourceCount(item);
                float cap = town.getTrading().getStorageCap(foodId);

                // If cap is 0 or very small, handle gracefully
                if (cap < 1.0f)
                    cap = 1.0f;

                // User logic: 100% base happiness at "min stock level" (e.g. 60% of cap)
                float minStockPct = com.quackers29.businesscraft.config.ConfigLoader.minStockPercent / 100.0f;
                // Safety clamp to avoid divide by zero if user sets 0%
                if (minStockPct < 0.01f)
                    minStockPct = 0.01f;

                float minStockLevel = cap * minStockPct;

                float ratio = current / minStockLevel;
                float baseHappiness = ratio * 50.0f;

                // Clamp max base to 50 (reached at minStockLevel)
                if (baseHappiness > 50.0f)
                    baseHappiness = 50.0f;

                town.setHappiness(baseHappiness);
            }
        }
    }

    private float getEffectiveCycleTime(ProductionRecipe recipe) {
        float baseTime = recipe.getBaseCycleTimeMinutes();
        float modifier = town.getUpgrades().getModifier(recipe.getId());

        // Modifier acts as speed multiplier.
        // 1.0 = Base Speed
        // 2.0 = Double Speed (Half Time)
        if (modifier <= 0.0001f)
            return Float.MAX_VALUE; // Effectively stopped

        return baseTime / modifier;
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
            ResolvedResource resolved = resolveDynamicAmount(output.resourceId, output.amountExpression);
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

            float current = 0f;
            float cap;

            // Non-item outputs first: tourist/wu are not in ResourceRegistry; checking them
            // after a null-type continue made tourist_cap / wu_cap stall dead code.
            if (resId.equals("tourist")) {
                if (!town.isTouristSpawningEnabled()) {
                    return "spawning_disabled";
                }
                current = town.getTouristCount() + town.getPendingTouristSpawns();
                cap = town.getUpgrades().getModifier("tourist_cap");
            } else if (resId.equals("wu")) {
                current = town.getWorkUnits();
                cap = town.getUpgrades().getModifier("wu_cap");
            } else {
                com.quackers29.businesscraft.economy.ResourceType type = com.quackers29.businesscraft.economy.ResourceRegistry
                        .get(resId);
                if (type == null) {
                    // Stat output (border, happiness, etc.) — no inventory stall
                    continue;
                }
                net.minecraft.world.item.Item item = com.quackers29.businesscraft.api.PlatformAccess.getRegistry()
                        .getItem(type.getMcItemId());
                if (item != null) {
                    current = town.getTotalResourceCount(item) + town.getInTransitResourceCount(item);
                }
                cap = town.getTrading().getStorageCap(resId);
            }

            // Items, tourists and work units arrive in whole units, remainder included
            if (current + Math.max(amount, carry.peek(outputKey(recipe, resId), amount)) > cap) {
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
        if (town.getUpgrades().getModifier(recipe.getId()) <= 0f) {
            return false;
        }
        if (!checkConditions(recipe)) {
            return false;
        }
        return outputsHaveRoom(recipe);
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
                ResolvedResource resolved = resolveDynamicAmount(amount.resourceId, amount.amountExpression);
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
        float startPop = ConfigLoader.defaultStartingPopulation;
        float startBorder = ConfigLoader.defaultBorderRadius;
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
