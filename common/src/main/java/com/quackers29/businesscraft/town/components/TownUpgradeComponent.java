package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.service.TownBoundaryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.function.Supplier;

public class TownUpgradeComponent implements TownComponent {
    private static final int AI_CHECK_INTERVAL_TICKS = 200;

    private static final Logger LOGGER = LoggerFactory.getLogger(TownUpgradeComponent.class);

    private final Town town;
    private final Set<String> unlockedNodes = new HashSet<>();
    private final Map<String, Integer> upgradeLevels = new HashMap<>(); // node -> level
    private final Map<String, Float> activeModifiers = new HashMap<>(); // target -> value
    /**
     * {@code input:} and {@code output:} factors from research and the town's biome. Kept apart from the
     * additive modifiers: these multiply (identity 1), so they are never summed into a stat or recipe id.
     */
    private List<RecipeFactor> recipeFactors = List.of();

    /** One multiplying recipe effect in force: its patterns and its factor at the current level. */
    public record RecipeFactor(Effect.Verb verb, String recipePattern, String resourcePattern, float factor) {
    }
    private final Map<String, Float> aiScores = new HashMap<>();
    private static final String BORDER = "border";
    private final TownBoundaryService boundaryService = new TownBoundaryService();
    private Supplier<Collection<Town>> neighbourTowns = this::townsInSameWorld;

    public Map<String, Float> getAiScores() {
        return Collections.unmodifiableMap(aiScores);
    }

    // Research tracking
    private String currentResearchNode = null;
    private float researchProgress = 0; // minutes accumulated

    public String getCurrentResearchNode() {
        return currentResearchNode;
    }

    public float getResearchProgress() {
        return researchProgress;
    }

    public TownUpgradeComponent(Town town) {
        this.town = town;
    }

    private int aiCheckCooldown = 0;
    /** Ticks until the scores shown beside running research are recalculated. */
    private int scoreRefreshCooldown = 0;
    private long idleTicks = 0;
    /** Ticks between persistence marks while research is advancing. */
    private static final int RESEARCH_SAVE_INTERVAL_TICKS = 100;
    private int researchSaveTicks = 0;
    private final CoarseStep coarseStep = new CoarseStep();

    /** Call once per game tick. Research and the idle AI advance once per {@link CoarseStep#TICKS}. */
    @Override
    public void tick() {
        if (coarseStep.advance()) {
            step();
        }
    }

    private void step() {
        if (currentResearchNode != null) {
            UpgradeNode node = UpgradeRegistry.get(currentResearchNode);
            if (node == null) {
                currentResearchNode = null;
                researchSaveTicks = 0;
                town.markDirty();
                return;
            }

            // Nothing is picked while research runs, but players still read the scores
            if (scoreRefreshCooldown <= 0) {
                scoreRefreshCooldown = AI_CHECK_INTERVAL_TICKS;
                refreshAiScores();
            }
            scoreRefreshCooldown -= CoarseStep.TICKS;

            // Research progress logic
            researchProgress += getResearchSpeed() * CoarseStep.MINUTES;

            if (CoarseStep.reached(researchProgress, getScaledResearchMinutes(currentResearchNode))) {
                completeResearch();
            } else {
                researchSaveTicks += CoarseStep.TICKS;
                if (researchSaveTicks >= RESEARCH_SAVE_INTERVAL_TICKS) {
                    researchSaveTicks = 0;
                    town.markSaveNeeded();
                }
            }
        } else {
            // Idle - AI check
            // The idle clock rides along with the next real change or the shutdown save
            idleTicks += CoarseStep.TICKS;
            if (aiCheckCooldown <= 0) {
                aiCheckCooldown = AI_CHECK_INTERVAL_TICKS;

                Map<String, Float> scores = refreshAiScores();

                // Pick best
                String nextNode = com.quackers29.businesscraft.town.ai.TownResearchAI.selectBestResearch(town, scores,
                        idleTicks);

                if (nextNode != null) {
                    startResearch(nextNode);
                }
            }
            aiCheckCooldown -= CoarseStep.TICKS;
        }
    }

    private Map<String, Float> refreshAiScores() {
        Map<String, Float> scores = com.quackers29.businesscraft.town.ai.TownResearchAI.calculatePriorities(town);
        aiScores.clear();
        aiScores.putAll(scores);
        return scores;
    }

    /** Research minutes earned per real minute: the town's own speed, floored, times the global dial. */
    public float getResearchSpeed() {
        float townSpeed = Math.max(1.0f + getModifier("research"),
                (float) ResearchConfig.get().minSpeedModifier);
        return townSpeed * (float) ResearchConfig.get().speedMultiplier;
    }

    public int getUpgradeLevel(String nodeId) {
        return upgradeLevels.getOrDefault(nodeId, 0);
    }

    public List<ResourceAmount> getUpgradeCost(String nodeId) {
        UpgradeNode node = UpgradeRegistry.get(nodeId);
        if (node == null)
            return Collections.emptyList();

        int currentLevel = getUpgradeLevel(nodeId); // Logic usually asks for cost of *next* level.
        // If current is 0, cost is for Level 1.
        // If current is 5, cost is for Level 6.
        // Code uses `currentLevel` to calc multiplier.
        // For Level 1 (current=0), mult should be 1.0.

        List<ResourceAmount> costs = node.getCosts();
        if (costs == null || costs.isEmpty())
            return Collections.emptyList();

        // Always use Exponential/Geometric scaling for costs (Simpler configuration)
        // Multiplier 1.1 means "Multiply by 1.1 each level" (Compound)
        // Level 0: 1.0
        // Level 1: 1.1
        // Level 2: 1.21
        float multiplier = (float) Math.pow(node.getCostMultiplier(), currentLevel);

        List<ResourceAmount> effectiveCosts = new ArrayList<>();

        for (ResourceAmount ra : costs) {
            effectiveCosts.add(new ResourceAmount(ra.resourceId, (int) Math.ceil(ra.amount * multiplier)));
        }
        return effectiveCosts;
    }

    public boolean canAffordResearch(String nodeId) {
        UpgradeNode node = UpgradeRegistry.get(nodeId);
        if (node == null)
            return false;

        int currentLevel = getUpgradeLevel(nodeId);

        // Check repeat limits
        if (!node.isRepeatable()) {
            if (currentLevel >= 1)
                return false;
        } else {
            if (node.getMaxRepeats() != -1 && currentLevel >= node.getMaxRepeats())
                return false;
        }

        return canPay(getUpgradeCost(nodeId));
    }

    /** Scaled prices are rounded per line. A spendable unit may fund only one line. */
    private boolean canPay(List<ResourceAmount> costs) {
        Map<String, Long> required = new HashMap<>();
        for (ResourceAmount cost : costs) {
            String id = cost.resourceId;
            if (isRequirement(id)) {
                // A population of three meets both pop:2 and pop:3.
                if (town.getStock(id) < cost.amount) return false;
                continue;
            }
            // Preserve whole stock counts above the exact integer range of float.
            long stock = id.equals("wu") ? town.getWorkUnits() : town.getResourceCount(id);
            long total = required.merge(id, Math.max(0L, (long) cost.amount), Long::sum);
            if (stock < total) return false;
        }
        return true;
    }

    public float getScaledResearchMinutes(String nodeId) {
        UpgradeNode node = UpgradeRegistry.get(nodeId);
        if (node == null)
            return 0;

        int currentLevel = getUpgradeLevel(nodeId);
        // Cost multiplier also applies to Time as per user request.
        float multiplier = (float) Math.pow(node.getCostMultiplier(), currentLevel);
        return node.getResearchMinutes() * multiplier;
    }

    /** Town statistics a node's cost list asks the town to have but never spends. */
    public static boolean isRequirement(String resourceId) {
        return resourceId.equals("tourism") || resourceId.startsWith("tourism_") || resourceId.equals("tourist")
                || resourceId.equals("pop") || resourceId.equals("happiness");
    }

    public void startResearch(String nodeId) {
        UpgradeNode node = UpgradeRegistry.get(nodeId);
        if (node == null) {
            LOGGER.error("StartResearch failed: {} not found in registry", nodeId);
            return;
        }

        int currentLevel = getUpgradeLevel(nodeId);
        // Check if fully maxed
        if (!node.isRepeatable()) {
            if (currentLevel >= 1) {
                LOGGER.debug("StartResearch failed: {} already unlocked", nodeId);
                return;
            }
        } else {
            if (node.getMaxRepeats() != -1 && currentLevel >= node.getMaxRepeats()) {
                LOGGER.debug("StartResearch failed: {} maxed out at level {}", nodeId, currentLevel);
                return;
            }
        }

        // check prereqs
        if (node.getPrereqNodes() != null) {
            for (String pre : node.getPrereqNodes()) {
                if (!isUnlocked(pre)) {
                    LOGGER.debug("StartResearch failed: {} missing prereq {}", nodeId, pre);
                    return; // Prereq missing
                }
            }
        }

        // Calculate dynamic costs
        List<ResourceAmount> costs = getUpgradeCost(nodeId); // Use helper

        if (!canPay(costs)) {
            LOGGER.debug("StartResearch failed: {} cannot afford the full cost", nodeId);
            return;
        }
        // Before paying, so the log judges the purchase on the stock the town chose it with.
        com.quackers29.businesscraft.api.ProductionTelemetry.get().researchChosen(town, nodeId);
        // Deduct
        Map<String, Long> paid = new java.util.LinkedHashMap<>();
        for (ResourceAmount ra : costs) {
            if (isRequirement(ra.resourceId))
                continue;

            long taken = town.getStockService().payCost(ra.resourceId, ra.amount);
            paid.merge(ra.resourceId, taken, Long::sum);
        }

        this.currentResearchNode = nodeId;
        this.researchProgress = 0;
        this.researchSaveTicks = 0;
        this.scoreRefreshCooldown = 0;
        this.idleTicks = 0;
        com.quackers29.businesscraft.api.ProductionTelemetry.get().researchStarted(
                town, nodeId, currentLevel + 1, paid);

        // Notification
        net.minecraft.server.level.ServerLevel level = com.quackers29.businesscraft.town.utils.TownNotificationUtils
                .getLevelForTown(town);
        if (level != null) {
            String suffix = (node.isRepeatable()) ? " " + (currentLevel + 1) : "";
            net.minecraft.network.chat.Component message = net.minecraft.network.chat.Component
                    .literal("Research started: ")
                    .withStyle(net.minecraft.ChatFormatting.BLUE)
                    .append(net.minecraft.network.chat.Component.literal(node.getDisplayName() + suffix)
                            .withStyle(net.minecraft.ChatFormatting.WHITE));

            com.quackers29.businesscraft.town.utils.TownNotificationUtils.broadcastToTown(level, town, message);
        }

        town.markDirty();
    }

    public void completeResearch() {
        if (currentResearchNode != null) {
            String nodeId = currentResearchNode;

            UpgradeNode node = UpgradeRegistry.get(nodeId);
            int newLevel = getUpgradeLevel(nodeId) + 1;

            // Notification setup
            String displayName = (node != null) ? node.getDisplayName() : nodeId;
            if (node != null && node.isRepeatable()) {
                displayName += " " + newLevel;
            }

            com.quackers29.businesscraft.api.ProductionTelemetry.get().researchCompleted(
                    town, nodeId, newLevel);
            unlockNode(nodeId); // Increments level
            currentResearchNode = null;
            researchProgress = 0;
            researchSaveTicks = 0;

            net.minecraft.server.level.ServerLevel level = com.quackers29.businesscraft.town.utils.TownNotificationUtils
                    .getLevelForTown(town);
            if (level != null) {
                net.minecraft.network.chat.Component message = net.minecraft.network.chat.Component
                        .literal("Research completed: ")
                        .withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD)
                        .append(net.minecraft.network.chat.Component.literal(displayName)
                                .withStyle(net.minecraft.ChatFormatting.WHITE));

                com.quackers29.businesscraft.town.utils.TownNotificationUtils.broadcastToTown(level, town, message);
            }

            town.markDirty();
        }
    }

    /**
     * Raises a node's level, with its chained unlocks. Border growth that would
     * reach into a neighbouring town is withheld; the rest of the upgrade applies.
     */
    public void unlockNode(String nodeId) {
        raiseLevel(nodeId, new HashSet<>());
        if (!town.isLoading()) {
            withholdBlockedBorderGrowth();
        }
        recalculateModifiers();
        town.markDirty();
    }

    private void withholdBlockedBorderGrowth() {
        float growth = computeModifiers().getOrDefault(BORDER, 0f) - getModifier(BORDER);
        if (growth > 0f && !canGrowBorderBy(growth)) {
            flatModifiers.merge(BORDER, -growth, Float::sum);
            LOGGER.info("Border growth of {} withheld for town '{}': it would reach into a neighbouring town",
                    growth, town.getName());
        }
    }

    /** True when adding {@code growth} to the border bonus keeps clear of every other town. */
    public boolean canGrowBorderBy(float growth) {
        int proposed = GeneralConfig.get().defaultBorderRadius + Math.max(0, (int) (getModifier(BORDER) + growth));
        return boundaryService.checkBorderExpansion(town, proposed, neighbourTowns.get()).isEmpty();
    }

    /** Replaces where neighbouring towns come from, for towns that are not in a live world. */
    void setNeighbourTowns(Supplier<Collection<Town>> towns) {
        this.neighbourTowns = towns;
    }

    private Collection<Town> townsInSameWorld() {
        for (TownManager manager : TownManager.getAllInstances()) {
            if (manager.getTown(town.getId()) == town) {
                return manager.getAllTowns().values();
            }
        }
        return Collections.emptyList();
    }

    /** @param chain the nodes currently being raised, so a cyclic upgrades.csv cannot recurse forever */
    private void raiseLevel(String nodeId, Set<String> chain) {
        chain.add(nodeId);
        int lvl = upgradeLevels.getOrDefault(nodeId, 0);

        upgradeLevels.put(nodeId, lvl + 1);
        unlockedNodes.add(nodeId);
        if (!town.isLoading()) {
            com.quackers29.businesscraft.api.ProductionTelemetry.get().upgradeLevel(town, nodeId, lvl + 1);
        }

        // Check for chained unlocks (Upgrade unlocking another Upgrade)
        UpgradeNode node = UpgradeRegistry.get(nodeId);
        if (node != null) {
            for (Effect effect : node.getEffects()) {
                String target = effect.getTarget();
                // grant:<node> raises that node too
                if (effect.getVerb() == Effect.Verb.GRANT && !chain.contains(target)
                        && UpgradeRegistry.get(target) != null) {
                    raiseLevel(target, chain);
                }
            }
        }
        chain.remove(nodeId);
    }

    private final Map<String, Float> flatModifiers = new HashMap<>(); // Permanent modifiers (e.g. from Biome)

    public void addFlatModifier(String key, float value) {
        flatModifiers.put(key, value);
        recalculateModifiers();
        town.markDirty();
    }

    public void accumulateFlatModifier(String key, float delta) {
        if (BORDER.equals(key) && delta > 0f && !town.isLoading() && !canGrowBorderBy(delta)) {
            return;
        }
        float current = flatModifiers.getOrDefault(key, 0f);
        flatModifiers.put(key, current + delta);
        recalculateModifiers();
        town.markDirty();
    }

    /** Applies the upgrade effects now in the registry, after {@code upgrades.csv} was reloaded. */
    public void refreshModifiers() {
        recalculateModifiers();
        town.markDirty();
    }

    // Recalculates all active modifiers based on unlocked nodes and flat modifiers
    private void recalculateModifiers() {
        Map<String, Float> computed = computeModifiers();
        activeModifiers.clear();
        activeModifiers.putAll(computed);
        recipeFactors = computeRecipeFactors();
        publishBorder();
    }

    /** The town's biome effects ({@code biomes.csv}); empty when no row matches. */
    private List<Effect> biomeEffects() {
        return com.quackers29.businesscraft.world.BiomeEffects.effectsFor(town.getBiome());
    }

    private List<RecipeFactor> computeRecipeFactors() {
        List<RecipeFactor> factors = new ArrayList<>();
        for (Effect effect : biomeEffects()) {
            if (effect.isRecipeFactor()) {
                factors.add(new RecipeFactor(effect.getVerb(), effect.getTarget(), effect.getResource(),
                        effect.getValue()));
            }
        }
        for (Map.Entry<String, Integer> entry : upgradeLevels.entrySet()) {
            UpgradeNode node = UpgradeRegistry.get(entry.getKey());
            if (node == null || entry.getValue() <= 0) {
                continue;
            }
            for (Effect effect : node.getEffects()) {
                if (effect.isRecipeFactor()) {
                    factors.add(new RecipeFactor(effect.getVerb(), effect.getTarget(), effect.getResource(),
                            node.calculateEffectValue(effect, entry.getValue())));
                }
            }
        }
        return List.copyOf(factors);
    }

    /**
     * The product of every {@code input:} (or {@code output:}) factor covering this recipe and resource: 1
     * when none does.
     */
    public float recipeFactor(Effect.Verb verb, String recipeId, String group, String resourceId) {
        float product = 1f;
        for (RecipeFactor factor : recipeFactors) {
            if (factor.verb() == verb && Effect.recipeMatches(factor.recipePattern(), recipeId, group)
                    && Effect.resourceMatches(factor.resourcePattern(), resourceId)) {
                product *= factor.factor();
            }
        }
        return product;
    }

    /** Every multiplying recipe effect in force. */
    public List<RecipeFactor> getRecipeFactors() {
        return recipeFactors;
    }

    private Map<String, Float> computeModifiers() {
        // Add flat modifiers first
        Map<String, Float> modifiers = new HashMap<>(flatModifiers);

        // The land: stat and speed effects of the town's biome, once
        for (Effect effect : biomeEffects()) {
            if (!effect.isRecipeFactor() && !effect.isUnlock()) {
                modifiers.merge(effect.getTarget(), effect.getValue(), Float::sum);
            }
        }

        for (Map.Entry<String, Integer> entry : upgradeLevels.entrySet()) {
            String nodeId = entry.getKey();
            int level = entry.getValue();

            UpgradeNode node = UpgradeRegistry.get(nodeId);
            if (node == null)
                continue;

            for (Effect effect : node.getEffects()) {
                // A grant only raises a node. A mistyped grant:<recipe> must not unlock that recipe.
                if (effect.getVerb() == Effect.Verb.GRANT && UpgradeRegistry.get(effect.getTarget()) == null) {
                    continue;
                }
                // input: and output: multiply; they live in recipeFactors
                if (effect.isRecipeFactor()) {
                    continue;
                }
                float value = node.calculateEffectValue(effect, level);
                modifiers.merge(effect.getTarget(), value, Float::sum);
            }
        }
        return modifiers;
    }

    private int publishedBorder = Integer.MIN_VALUE;

    /** Records the radius already in effect so the next real change is the first event. */
    public void baselineBorder() {
        publishedBorder = town.getBoundaryRadius();
    }

    private void publishBorder() {
        int radius = town.getBoundaryRadius();
        if (town.isLoading() || publishedBorder == Integer.MIN_VALUE) {
            publishedBorder = radius;
            return;
        }
        if (radius != publishedBorder) {
            int before = publishedBorder;
            publishedBorder = radius;
            com.quackers29.businesscraft.api.ProductionTelemetry.get().border(town, before, radius);
        }
    }

    // ... getters ...

    public float getModifier(String target) {
        Float value = activeModifiers.get(target);
        if (value != null) {
            return value;
        }
        // A need of needs.csv is always unlocked, at full speed unless research changes it
        return com.quackers29.businesscraft.production.NeedsRegistry.isNeed(target) ? 1f : 0f;
    }

    /** Whether a node is researched, or for a {@code biome:} requirement whether the town is in that biome. */
    public boolean isUnlocked(String nodeId) {
        if (UpgradeNode.isBiomePrereq(nodeId)) {
            return UpgradeNode.biomeAllows(nodeId, town.getBiome());
        }
        return upgradeLevels.getOrDefault(nodeId, 0) > 0;
    }

    public Set<String> getUnlockedNodes() {
        return Collections.unmodifiableSet(unlockedNodes);
    }

    public Map<String, Integer> getUpgradeLevels() {
        return Collections.unmodifiableMap(upgradeLevels);
    }

    /** Ticks spent without research, which the AI's patience is measured against. */
    public long getIdleTicks() {
        return idleTicks;
    }

    /** Permanent modifiers, for example from the biome. */
    public Map<String, Float> getFlatModifiers() {
        return Collections.unmodifiableMap(flatModifiers);
    }

    /** Replaces research state with stored data and rebuilds the modifiers. */
    public void restore(Map<String, Integer> levels, String researchNode, float progress, long storedIdleTicks,
            Map<String, Float> storedFlatModifiers) {
        unlockedNodes.clear();
        upgradeLevels.clear();
        upgradeLevels.putAll(levels);
        unlockedNodes.addAll(levels.keySet());
        currentResearchNode = researchNode;
        researchProgress = progress;
        idleTicks = storedIdleTicks;
        researchSaveTicks = 0;
        flatModifiers.clear();
        flatModifiers.putAll(storedFlatModifiers);
        recalculateModifiers();
    }
}
