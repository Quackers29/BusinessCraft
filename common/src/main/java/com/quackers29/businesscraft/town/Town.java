package com.quackers29.businesscraft.town;

import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.config.ContractConfig;
import java.util.function.Consumer;
import com.quackers29.businesscraft.core.ResourceId;
import net.minecraft.core.BlockPos;
import java.util.UUID;

import java.util.Map;
import java.util.HashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.town.components.TownEconomyComponent;
import com.quackers29.businesscraft.town.service.TownReserveService;
import com.quackers29.businesscraft.town.service.TownStockService;
import com.quackers29.businesscraft.town.components.TownProductionComponent;
import com.quackers29.businesscraft.town.components.TownUpgradeComponent;
import com.quackers29.businesscraft.town.components.TownContractComponent;
import com.quackers29.businesscraft.api.ITownDataProvider;
import com.quackers29.businesscraft.town.data.PlatformManager;
import com.quackers29.businesscraft.town.data.TownPaymentBoard;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.stream.Collectors;

public class Town implements ITownDataProvider, com.quackers29.businesscraft.town.ai.ITownState {
    /** Visit history entries each town keeps. */
    public static final int MAX_VISIT_HISTORY = 50;
    private static final int RESEARCH_WANTS_INTERVAL_TICKS = 100;

    private static final Logger LOGGER = LoggerFactory.getLogger(Town.class);
    private final UUID id;
    private final BlockPos position;
    private String name;
    private final TownEconomyComponent economy = new TownEconomyComponent();
    private final Map<UUID, Long> visitors = new HashMap<>();
    private int touristCount = 0; // Track tourists separately from population
    private String biome = "Unknown";
    private String biomeVariant = "Unknown";
    private boolean touristSpawningEnabled;
    // Pending tourist spawns buffer (accumulated from production)
    private int pendingTouristSpawns = 0;

    // Work Units (WU) - Special resource
    private long workUnits = 0;

    @Override
    public long getWorkUnits() {
        return workUnits;
    }

    public void setWorkUnits(long amount) {
        long before = this.workUnits;
        this.workUnits = Math.max(0, amount);
        if (!loading && this.workUnits != before) {
            com.quackers29.businesscraft.api.ProductionTelemetry.get().workUnits(this, before, this.workUnits);
        }
        markDirty();
    }

    /**
     * Adds work units to the town. Can be negative to remove.
     * Clamps to 0 and Cap.
     */
    public void addWorkUnits(long amount) {
        long before = this.workUnits;
        long cap = getWorkUnitCap();
        try {
            this.workUnits = Math.addExact(this.workUnits, amount);
        } catch (ArithmeticException e) {
            this.workUnits = amount > 0 ? Long.MAX_VALUE : 0;
        }

        if (this.workUnits < 0)
            this.workUnits = 0;
        if (cap > 0 && this.workUnits > cap)
            this.workUnits = cap;

        if (!loading && this.workUnits != before) {
            com.quackers29.businesscraft.api.ProductionTelemetry.get().workUnits(this, before, this.workUnits);
        }
        markDirty();
    }

    @Override
    public long getWorkUnitCap() {
        // Cap determined by upgrades
        return (long) upgrades.getModifier("wu_cap");
    }

    // Cumulative tourism stats
    private long totalTouristsArrived = 0;
    private double totalTouristDistance = 0.0;

    // Visit history storage - moved from TownBlockEntity
    private final List<VisitHistoryRecord> visitHistory = new ArrayList<>();

    // Payment board system - replaces communal storage
    private final TownPaymentBoard paymentBoard = new TownPaymentBoard();

    // Escrow storage - resources locked in auctions, by resource id
    private final Map<String, Long> escrowedResources = new HashMap<>();

    // Components
    private final TownStockService stockService;
    private final TownReserveService reserves;
    private final com.quackers29.businesscraft.town.service.TownCostService costs;
    private final TownProductionComponent production;
    private final TownUpgradeComponent upgrades;
    private final TownContractComponent contracts;

    public Town(UUID id, BlockPos pos, String name) {
        this.id = id;
        this.position = pos;
        this.name = name;
        this.touristSpawningEnabled = true;

        this.stockService = new TownStockService(this);
        this.reserves = new TownReserveService(this);
        this.costs = new com.quackers29.businesscraft.town.service.TownCostService(this);
        this.production = new TownProductionComponent(this);
        this.upgrades = new TownUpgradeComponent(this);
        this.contracts = new TownContractComponent(this);
        platformManager.setChangeCallback(this::markChanged);

        // Initialize with default starting population. Direct write: the first real
        // change after this is what the event log records.
        economy.setPopulation(GeneralConfig.get().defaultStartingPopulation);
        upgrades.baselineBorder();
    }

    // Stats
    public static final float DEFAULT_HAPPINESS = 50.0f;
    private float happiness = DEFAULT_HAPPINESS; // 0-100
    /** Ticks for one point of visitor cheer to fade: 10 points last one in-game day. */
    private static final int CHEER_FADE_TICKS_PER_POINT = 2400;
    /** Temporary happiness from arriving tourists, added on top of {@link #happiness}. */
    private float visitorCheer;
    private boolean loading;
    private final PlatformManager platformManager = new PlatformManager();

    /** This town's platforms: the only server copy, usable whether or not any of its chunks are loaded. */
    public PlatformManager getPlatformManager() {
        return platformManager;
    }

    /** Bumps on every {@link #markDirty()} so block entities can sync only after a real change. */
    private int revision;

    /** Flags the owning saved data for writing; null until the town is stored in one. */
    private transient Runnable dirtyCallback;

    public void setDirtyCallback(Runnable dirtyCallback) {
        this.dirtyCallback = dirtyCallback;
    }

    public boolean isLoading() {
        return loading;
    }

    public TownUpgradeComponent getUpgrades() {
        return upgrades;
    }

    public float getHappiness() {
        float modifier = upgrades.getModifier("happiness");
        return Math.max(0.0f, Math.min(100.0f, this.happiness + modifier + visitorCheer));
    }

    public float getVisitorCheer() {
        return visitorCheer;
    }

    /** Raises visitor cheer to {@code points}; repeat arrivals refresh it and never stack. */
    public void cheerVisitors(float points) {
        if (points > visitorCheer) {
            visitorCheer = points;
            markChanged();
        }
    }

    public void setHappiness(float happiness) {
        if (Float.compare(this.happiness, happiness) == 0) {
            return;
        }
        this.happiness = happiness;
        markChanged();
    }

    public void adjustHappiness(float delta) {
        setHappiness(Math.max(0.0f, Math.min(100.0f, this.happiness + delta)));
    }

    public int getRevision() {
        return revision;
    }

    public TownContractComponent getContracts() {
        return contracts;
    }

    private final Map<String, Long> wantedResources = new HashMap<>();
    private final com.quackers29.businesscraft.town.ai.WantsSchedule wantsSchedule =
            new com.quackers29.businesscraft.town.ai.WantsSchedule();

    public void tick() {
        if (visitorCheer > 0) {
            visitorCheer = Math.max(0.0f, visitorCheer - 1.0f / CHEER_FADE_TICKS_PER_POINT);
            markSaveNeeded();
        }
        economy.tick();
        if (ProductionConfig.get().enabled) {
            production.tick();
        }
        // Option C: tourism recipe is owned by the tourist system, not production.enabled
        if (TouristConfig.get().enabled) {
            production.tickTourismRecipe();
        }
        production.markProgressForSave();
        if (ContractConfig.get().enabled) contracts.tick(); // Phase 11 global toggle
        if (ResearchConfig.get().enabled) upgrades.tick(); // Phase 11 global toggle

        if (wantsSchedule.takeDue(upgrades.getCurrentResearchNode(), RESEARCH_WANTS_INTERVAL_TICKS)) {
            calculateWants();
        }
    }

    public void calculateWants() {
        production.withCachedRates(() -> {
            wantedResources.clear();
            // Materials stalled recipes lack and the town cannot make fast enough (economy step 4)
            if (ProductionConfig.get().enabled && ProductionConfig.get().wantStalledInputs) {
                wantedResources.putAll(production.stalledMaterialWants());
            }
            if (!ResearchConfig.get().enabled) {
                return;
            }
            String bestNodeId = com.quackers29.businesscraft.town.ai.TownResearchAI.getBestUpgradeTarget(this);

            // If we are already researching the best target, we don't "want" resources for
            // it (we already paid)
            if (bestNodeId != null && bestNodeId.equals(upgrades.getCurrentResearchNode())) {
                bestNodeId = null;
            }

            if (bestNodeId != null) {
                List<com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount> costs = upgrades
                        .getUpgradeCost(bestNodeId);
                for (com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount ra : costs) {
                    // Skip non-consumable stats like tourism
                    if (ra.resourceId.startsWith("tourism_"))
                        continue;

                    com.quackers29.businesscraft.economy.ResourceType type = com.quackers29.businesscraft.economy.ResourceRegistry
                            .get(ra.resourceId);
                    if (type == null)
                        continue;

                    long stored = getResourceCount(ra.resourceId);
                    long needed = (long) Math.ceil(ra.amount);
                    if (stored < needed) {
                        // Store as negative value representing the deficit (Want: -100 means we need
                        // 100 more)
                        wantedResources.merge(ra.resourceId, stored - needed, Math::min);
                    }
                }
            }
        });
    }

    public Map<String, Long> getWantedResources() {
        return Collections.unmodifiableMap(wantedResources);
    }

    @Override
    public void addResource(String resourceId, long count) {
        if (resourceId == null || count == 0) {
            return;
        }
        economy.addResource(resourceId, count);
        markDirty();
    }

    /** Adds a possibly fractional number of units; see {@link TownStockService#depositItem}. */
    public void depositUnits(String resourceId, double units) {
        economy.getResources().deposit(resourceId, units);
        markDirty();
    }

    @Override
    public long getResourceCount(String resourceId) {
        return economy.getResourceCount(resourceId);
    }

    @Override
    public Map<String, Long> getAllResources() {
        return economy.getResources().getAllResources();
    }

    public Map<String, Long> getEscrowedResources() {
        return Collections.unmodifiableMap(escrowedResources);
    }

    public void addEscrowResource(String resourceId, long count) {
        if (resourceId == null || count == 0)
            return;

        long current = escrowedResources.getOrDefault(resourceId, 0L);

        if (count > 0) {
            try {
                escrowedResources.put(resourceId, Math.addExact(current, count));
            } catch (ArithmeticException e) {
                escrowedResources.put(resourceId, Long.MAX_VALUE);
            }
        } else {
            // Subtraction / removing from escrow
            long newAmount = Math.max(0, current + count);
            if (newAmount == 0) {
                escrowedResources.remove(resourceId);
            } else {
                escrowedResources.put(resourceId, newAmount);
            }
        }
        markDirty();
    }

    public void removeEscrowResource(String resourceId, long count) {
        addEscrowResource(resourceId, -count);
    }

    public long getEscrowResourceCount(String resourceId) {
        return escrowedResources.getOrDefault(resourceId, 0L);
    }

    public long getTotalResourceCount(String resourceId) {
        return getResourceCount(resourceId) + getEscrowResourceCount(resourceId);
    }

    public long getInTransitResourceCount(String resourceId) {
        return getContracts().getInTransitResourceCount(resourceId);
    }

    // ================================
    // Town Boundary System Methods
    // ================================

    /**
     * Boundary radius in blocks: {@link GeneralConfig#defaultBorderRadius} plus the
     * {@code border} bonus earned from upgrades and recipes. Independent of population.
     * Population-linked growth is optional via production recipes (e.g. crowded pop → border).
     */
    public int getBoundaryRadius() {
        return GeneralConfig.get().defaultBorderRadius + Math.max(0, (int) upgrades.getModifier("border"));
    }

    @Override
    public boolean isUnlocked(String nodeId) {
        if (com.quackers29.businesscraft.production.UpgradeNode.isBiomePrereq(nodeId)) {
            return com.quackers29.businesscraft.production.UpgradeNode.biomeAllows(nodeId, getBiome());
        }
        return upgrades.getUnlockedNodes().contains(nodeId);
    }

    @Override
    public int getUpgradeLevel(String nodeId) {
        return upgrades.getUpgradeLevel(nodeId);
    }

    /**
     * Checks if a position is within the town's boundary
     * 
     * @param pos The position to check
     * @return true if the position is inside the town's radius
     */
    public boolean isPositionInside(BlockPos pos) {
        if (pos == null)
            return false;

        // Simple distance check (cylindrical or spherical? typically cylindrical for
        // towns)
        // Using cylindrical distance (ignoring Y) for now as it's more standard for
        // town claims,
        // but spherical (distSqr) is easier and matches `wouldOverlapWith`.
        // Let's match `wouldOverlapWith` logic which uses 3D distance by default
        // distSqr on BlockPos.

        // Actually, for player detection, 2D (horizontal) radius is often better so
        // players
        // strictly above/below are still included, but let's stick to simple 3D
        // distance
        // first as it's safe.
        // WAIT: `wouldOverlapWith` uses `this.position.distSqr(otherTown.position)`.

        double distanceSqr = this.position.distSqr(pos);
        int radius = getBoundaryRadius();

        return distanceSqr <= (radius * radius);
    }

    /**
     * Checks if this town's boundary would overlap with another town's boundary
     * 
     * @param otherTown The other town to check against
     * @return true if boundaries would overlap, false otherwise
     */
    public boolean wouldOverlapWith(Town otherTown) {
        if (otherTown == null)
            return false;

        double distance = Math.sqrt(this.position.distSqr(otherTown.position));
        double requiredDistance = this.getBoundaryRadius() + otherTown.getBoundaryRadius();

        boolean wouldOverlap = distance < requiredDistance;
        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                "Boundary overlap check: {} vs {} - distance: {}, required: {}, overlap: {}",
                this.name, otherTown.name, distance, requiredDistance, wouldOverlap);

        return wouldOverlap;
    }

    /**
     * Calculates the minimum distance required between this town and another
     * 
     * @param otherTown The other town
     * @return The minimum required distance in blocks
     */
    public double getMinimumDistanceRequired(Town otherTown) {
        if (otherTown == null)
            return this.getBoundaryRadius();

        double minDistance = this.getBoundaryRadius() + otherTown.getBoundaryRadius();
        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                "Minimum distance between {} and {}: {} ({}+{})",
                this.name, otherTown.name, minDistance, this.getBoundaryRadius(), otherTown.getBoundaryRadius());

        return minDistance;
    }

    /** True while spawning is enabled and the population has reached {@link TouristConfig#minPopulation}. */
    @Override
    public boolean canSpawnTourists() {
        return touristSpawningEnabled && getPopulation() >= TouristConfig.get().minPopulation;
    }

    /** True if spawning is allowed and the count is below both the global and the town cap. */
    @Override
    public boolean canAddMoreTourists() {
        return canSpawnTourists()
                && touristCount < TouristConfig.get().maxPerTown
                && touristCount < getMaxTourists();
    }

    /** The town's tourist cap: the {@code tourist_cap} upgrade modifier, truncated. */
    @Override
    public long getMaxTourists() {
        return (int) upgrades.getModifier("tourist_cap");
    }

    /** Counts one more tourist; ignored if the town cannot spawn tourists or is at its cap. */
    public void addTourist() {
        if (!canSpawnTourists() || touristCount >= getMaxTourists()) {
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, "Cannot add tourist to town {}: {}/{}", name,
                    touristCount, getMaxTourists());
            return;
        }
        setTouristCount(touristCount + 1);
    }

    /** Counts one tourist fewer; ignored when there are none. */
    public void removeTourist() {
        if (touristCount > 0) {
            setTouristCount(touristCount - 1);
        }
    }

    public long getTouristCount() {
        return touristCount;
    }

    /**
     * Sets the tourist count directly, without the cap checks.
     * 
     * @param count The new tourist count
     */
    public void setTouristCount(int count) {
        this.touristCount = count;
        markDirty();
    }

    /** The town's own persisted values; components, platforms and the payment board hold theirs. */
    public record SavedState(int touristCount, long totalTouristsArrived, double totalTouristDistance, String biome,
            String biomeVariant, long workUnits, float happiness, float visitorCheer, int pendingTouristSpawns,
            boolean touristSpawningEnabled, Map<UUID, Long> visitors, List<VisitHistoryRecord> visitHistory,
            Map<String, Long> wantedResources, Map<String, Long> escrowedResources) {
    }

    public SavedState captureState() {
        return new SavedState(touristCount, totalTouristsArrived, totalTouristDistance, biome, biomeVariant,
                workUnits, happiness, visitorCheer, pendingTouristSpawns, touristSpawningEnabled,
                Collections.unmodifiableMap(visitors), Collections.unmodifiableList(visitHistory),
                Collections.unmodifiableMap(wantedResources), Collections.unmodifiableMap(escrowedResources));
    }

    /**
     * Rebuilds a stored town.
     *
     * @param loadParts fills the components, platforms and payment board while the town is still loading
     */
    public static Town restore(UUID id, BlockPos pos, String name, SavedState state, Consumer<Town> loadParts) {
        Town town = new Town(id, pos, name);
        town.loading = true;
        town.touristCount = state.touristCount();
        town.totalTouristsArrived = state.totalTouristsArrived();
        town.totalTouristDistance = state.totalTouristDistance();
        town.biome = state.biome();
        town.biomeVariant = state.biomeVariant();
        town.workUnits = Math.max(0, state.workUnits());
        town.happiness = state.happiness();
        town.visitorCheer = state.visitorCheer();
        town.pendingTouristSpawns = state.pendingTouristSpawns();
        town.touristSpawningEnabled = state.touristSpawningEnabled();
        town.visitors.putAll(state.visitors());
        town.visitHistory.addAll(state.visitHistory());
        town.wantedResources.putAll(state.wantedResources());
        state.escrowedResources().forEach((resourceId, amount) -> {
            if (amount > 0) {
                town.escrowedResources.put(resourceId, amount);
            }
        });
        loadParts.accept(town);
        town.loading = false;
        town.upgrades.baselineBorder();
        return town;
    }

    public String getName() {
        return name;
    }

    /**
     * Sets a new name for this town
     * 
     * @param newName The new name for the town
     */
    public void setName(String newName) {
        if (java.util.Objects.equals(this.name, newName)) {
            return;
        }
        this.name = newName;
        markChanged();
    }

    public long getPopulation() {
        return economy.getPopulation();
    }

    public void setPopulation(int population) {
        long before = economy.getPopulation();
        economy.setPopulation(population);
        long after = economy.getPopulation();
        if (!loading && before != after) {
            com.quackers29.businesscraft.api.ProductionTelemetry.get().population(this, before, after);
            markDirty();
        }
    }

    public UUID getId() {
        return id;
    }

    public BlockPos getPosition() {
        return position;
    }

    public void setTouristSpawningEnabled(boolean enabled) {
        if (this.touristSpawningEnabled == enabled) {
            return;
        }
        this.touristSpawningEnabled = enabled;
        markChanged();
    }

    public void addVisitor(UUID fromTownId) {
        visitors.merge(fromTownId, 1L, Long::sum);
        markChanged();
    }

    public int getPendingTouristSpawns() {
        return pendingTouristSpawns;
    }

    public void setPendingTouristSpawns(int count) {
        this.pendingTouristSpawns = count;
        markDirty();
    }

    public void addPendingTouristSpawns(int count) {
        this.pendingTouristSpawns += count;
        markDirty();
    }

    public int getTotalVisitors() {
        return (int) Math.min(Integer.MAX_VALUE, visitors.values().stream().mapToLong(Long::longValue).sum());
    }

    public long getTotalTouristsArrived() {
        return totalTouristsArrived;
    }

    public double getTotalTouristDistance() {
        return totalTouristDistance;
    }

    public boolean isTouristSpawningEnabled() {
        return touristSpawningEnabled;
    }

    public String getBiome() {
        return biome;
    }

    public void setBiome(String biome) {
        this.biome = biome;
        // The biome's effects (biomes.csv) change with it
        if (upgrades != null) {
            upgrades.refreshModifiers();
        }
        markDirty();
    }

    public String getBiomeVariant() {
        return biomeVariant;
    }

    public void setBiomeVariant(String biomeVariant) {
        this.biomeVariant = biomeVariant;
        markDirty();
    }

    @Override
    public UUID getTownId() {
        return id;
    }

    private void markChanged() {
        if (!loading) {
            markDirty();
        }
    }

    /**
     * Flags the saved data for writing without bumping {@link #getRevision()}, for values that
     * creep steadily (research and recipe progress) and must not trigger a client sync each time.
     */
    public void markSaveNeeded() {
        if (dirtyCallback != null) {
            dirtyCallback.run();
        }
    }

    @Override
    public void markDirty() {
        revision++;
        if (dirtyCallback != null) {
            dirtyCallback.run();
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                    "Marked town '{}' (id: {}) as dirty", this.name, this.id);
        } else {
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                    "Town '{}' (id: {}) marked dirty without a save callback (not stored yet)",
                    this.name, this.id);
        }
    }

    @Override
    public String getTownName() {
        return getName();
    }

    // Visit history implementation
    @Override
    public void recordVisit(UUID originTownId, int count, BlockPos originPos) {
        recordVisit(originTownId, count, originPos, Double.NaN);
    }

    /**
     * Records a visit. A positive {@code distancePerVisitor} is the payable path
     * length (already clamped). Anything else falls back to the straight-line
     * distance from the origin block, which is what seeded history and unit tests use.
     */
    public void recordVisit(UUID originTownId, int count, BlockPos originPos, double distancePerVisitor) {
        long timestamp = System.currentTimeMillis();

        // Create the visit record
        VisitHistoryRecord record = new VisitHistoryRecord(timestamp, originTownId, count, originPos);

        // Add to the beginning of the list (newest first)
        visitHistory.add(0, record);

        // Trim if we exceed the maximum history size
        while (visitHistory.size() > MAX_VISIT_HISTORY) {
            visitHistory.remove(visitHistory.size() - 1);
        }

        // Update cumulative stats
        this.totalTouristsArrived += count;

        if (originPos != null && originPos != BlockPos.ZERO) {
            double distance = distancePerVisitor > 0 && !Double.isNaN(distancePerVisitor)
                    ? distancePerVisitor
                    : Math.sqrt(this.position.distSqr(originPos));
            this.totalTouristDistance += distance * count; // Weighted by visitor count
        }

        // Mark as dirty to ensure it's saved
        markDirty();
    }

    @Override
    public List<VisitHistoryRecord> getVisitHistory() {
        return Collections.unmodifiableList(visitHistory);
    }

    /**
     * Get the count of a specific item in the payment buffer
     *
     * @param item The item to check
     * @return The amount stored
     */
    public long getCommunalStorageCount(ResourceId item) {
        return paymentBoard.getBufferStorage().getOrDefault(item, 0L);
    }

    /**
     * Get all items in the payment buffer
     *
     * @return Map of all items and their counts
     */
    public Map<ResourceId, Long> getAllCommunalStorageItems() {
        return paymentBoard.getBufferStorage();
    }

    /**
     * Get the payment board for this town
     * 
     * @return The TownPaymentBoard instance
     */
    public TownPaymentBoard getPaymentBoard() {
        return paymentBoard;
    }

    /** Stock measured against use: reserve hours and the buy and sell targets. */
    public TownReserveService getReserves() {
        return reserves;
    }

    /** This town's own cost of making each resource: its reservation prices. */
    public com.quackers29.businesscraft.town.service.TownCostService getCosts() {
        return costs;
    }

    public TownStockService getStockService() {
        return stockService;
    }

    public com.quackers29.businesscraft.town.components.TownProductionComponent getProduction() {
        return production;
    }

    public com.quackers29.businesscraft.town.components.TownEconomyComponent getEconomy() {
        return economy;
    }

    // --- ITownState Implementation ---
    @Override
    public float getStock(String resourceId) {
        return stockService.getStock(resourceId);
    }

    @Override
    public float getStorageCap(String resourceId) {
        return stockService.getStorageCap(resourceId);
    }

    @Override
    public float getProductionRate(String resourceId) {
        return production.getProductionRate(resourceId);
    }

    @Override
    public float getConsumptionRate(String resourceId) {
        return production.getConsumptionRate(resourceId);
    }

    @Override
    public float getStatCap(String statId) {
        return upgrades.getModifier(statId + "_cap");
    }

    @Override
    public java.util.Set<String> getShortInputs() {
        return production.getShortInputs();
    }

    @Override
    public boolean meetsConditions(com.quackers29.businesscraft.production.ProductionRecipe recipe) {
        return production.meetsConditions(recipe);
    }

    @Override
    public boolean canGrowBorderBy(float growth) {
        return upgrades.canGrowBorderBy(growth);
    }

    @Override
    public boolean isRecipeRunning(String recipeId) {
        return upgrades.getModifier(recipeId) > 0f;
    }
}
