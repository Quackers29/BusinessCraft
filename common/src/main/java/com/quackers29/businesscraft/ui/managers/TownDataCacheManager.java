package com.quackers29.businesscraft.ui.managers;

import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.api.ITownDataProvider;
import com.quackers29.businesscraft.api.ITownDataProvider.VisitHistoryRecord;
import com.quackers29.businesscraft.client.ClientStateReset;
import com.quackers29.businesscraft.contract.viewmodel.ContractDetailViewModel;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModel;
import com.quackers29.businesscraft.data.cache.TownDataCache;
import com.quackers29.businesscraft.menu.TownInterfaceMenu;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages town data caching and provides consolidated access to cached data.
 * Extracted from TownInterfaceScreen to improve code organization.
 */
public class TownDataCacheManager {
    private final TownDataCache dataCache;
    private final TownInterfaceMenu menu;

    // Static cache for trading view-model (Global sync)
    private static TradingViewModel globalTradingViewModel;

    // Static cache for contract list view-models (per-tab)
    private static final Map<String, ContractListCache> contractListCache = new ConcurrentHashMap<>();

    // Static cache for contract detail view-model (single contract at a time)
    private static ContractDetailCache contractDetailCache = null;

    static {
        ClientStateReset.register("townData", TownDataCacheManager::clearSharedCaches);
    }

    /** Drops everything synced from the server that is shared between screens. */
    public static void clearSharedCaches() {
        globalTradingViewModel = null;
        clearContractListCache();
        clearContractDetailCache();
    }

    /**
     * Cache entry for a contract list tab.
     */
    public static class ContractListCache {
        public final List<ContractSummaryViewModel> contracts;
        public final int page;
        public final int pageSize;
        public final int totalCount;
        public final boolean hasMore;
        public final long serverTime;
        public final long cacheTime;

        public ContractListCache(List<ContractSummaryViewModel> contracts, int page, int pageSize,
                int totalCount, boolean hasMore, long serverTime) {
            this.contracts = new ArrayList<>(contracts);
            this.page = page;
            this.pageSize = pageSize;
            this.totalCount = totalCount;
            this.hasMore = hasMore;
            this.serverTime = serverTime;
            this.cacheTime = System.currentTimeMillis();
        }
    }

    /**
     * Updates the global trading view-model.
     * Called by TradingViewModelSyncPacket.
     */
    public static void updateTradingViewModel(TradingViewModel viewModel) {
        globalTradingViewModel = viewModel;
    }

    /**
     * Creates a new cache manager.
     * 
     * @param dataCache The town data cache (can be null)
     * @param menu      The town interface menu for fallback data
     */
    public TownDataCacheManager(TownDataCache dataCache, TownInterfaceMenu menu) {
        this.dataCache = dataCache;
        this.menu = menu;
    }

    /**
     * Gets the cached town name.
     * 
     * @return The town name
     */
    public String getCachedTownName() {
        if (dataCache != null) {
            return dataCache.getTownName();
        }
        return menu.getTownName();
    }

    /**
     * Gets the cached population count.
     * FIX: Now uses view-model instead of ContainerData to avoid client-side sync
     * issues.
     *
     * @return The population count
     */
    public int getCachedPopulation() {
        // NEW: Use resource view-model which syncs reliably
        var viewModel = getResourceViewModel();
        if (viewModel != null) {
            return (int) viewModel.getPopulation();
        }

        // FALLBACK: Legacy data sources (should rarely be used)
        if (dataCache != null) {
            return dataCache.getPopulation();
        }
        return menu.getTownPopulation();
    }

    /**
     * Gets the cached maximum tourists.
     * FIX: Now uses view-model instead of ContainerData to avoid client-side sync
     * issues.
     *
     * @return The maximum tourist count
     */
    private int getCachedMaxTourists() {
        // NEW: Use resource view-model which syncs reliably
        var viewModel = getResourceViewModel();
        if (viewModel != null) {
            return (int) viewModel.getMaxTourists();
        }

        // FALLBACK: Legacy data sources (should rarely be used)
        if (dataCache != null) {
            return dataCache.getMaxTourists();
        }
        return menu.getMaxTourists();
    }

    /**
     * Gets the cached resources map.
     * 
     * @return Map of items to quantities
     */
    public Map<Item, Long> getCachedResources() {
        if (dataCache != null) {
            return dataCache.getAllResources();
        }
        return menu.getAllResources();
    }

    /**
     * Gets a formatted tourist string for display.
     * FIX: Now uses view-model instead of ContainerData to avoid client-side sync
     * issues.
     *
     * @return Formatted string like "5/10"
     */
    public String getTouristString() {
        // NEW: Use resource view-model which syncs reliably
        var viewModel = getResourceViewModel();
        if (viewModel != null) {
            return viewModel.getTouristString();
        }

        // FALLBACK: Legacy approach (should rarely be used)
        int current = menu.getCurrentTourists();
        int max = getCachedMaxTourists();
        if (current < 0)
            return "Loading...";
        return current + "/" + max;
    }

    /**
     * Invalidates the cache if available.
     */
    public void invalidateCache() {
        if (dataCache != null) {
            dataCache.invalidateAll();
        }
    }

    /** Receiver for TownOverviewSyncPacket. The overview tab reads TownInterfaceViewModel instead. */
    public void updateOverviewData(float happiness, String biome, String biomeVariant, String currentResearch,
            float researchProgress,
            int dailyTickInterval, Map<String, Float> activeProductions, Map<String, Integer> upgradeLevels,
            float populationCap, int totalTouristsArrived, double totalTouristDistance, float borderRadius,
            Map<String, Float> aiScores) {
        // Nothing to store
    }

    public float getCachedBorderRadius() {
        var vm = getInterfaceViewModel();
        return (vm != null) ? vm.getBorderRadius() : ConfigLoader.defaultBorderRadius;
    }

    /** Server-calculated research speed multiplier. */
    public float getCachedResearchSpeed() {
        var upgradeViewModel = getUpgradeViewModel();
        if (upgradeViewModel != null) {
            return upgradeViewModel.getResearchSpeedMultiplier();
        }
        return 1.0f;
    }

    /** Server-calculated research speed tooltip. */
    public String getResearchSpeedTooltip() {
        var upgradeViewModel = getUpgradeViewModel();
        if (upgradeViewModel != null) {
            return upgradeViewModel.getResearchSpeedTooltip();
        }
        return "Loading...";
    }

    public int getCachedTotalTouristsArrived() {
        var vm = getInterfaceViewModel();
        return (vm != null) ? vm.getTotalTouristsArrived() : 0;
    }

    public double getCachedTotalTouristDistance() {
        var vm = getInterfaceViewModel();
        return (vm != null) ? vm.getTotalTouristDistance() : 0.0;
    }

    /**
     * Replaced by TownInterfaceViewModel.getHappinessDisplay() /
     * getHappinessStatus()
     * Returning raw float for compatibility where needed, parsed from display if
     * possible or 50f
     */
    public float getCachedHappiness() {
        var vm = getInterfaceViewModel();
        if (vm != null) {
            try {
                String disp = vm.getHappinessDisplay().replace("%", "").trim();
                return Float.parseFloat(disp);
            } catch (Exception e) {
            }
        }
        return 50f;
    }

    public String getCachedBiome() {
        var vm = getInterfaceViewModel();
        return (vm != null) ? vm.getBiomeFormatted() : "Unknown";
    }

    public String getCachedBiomeVariant() {
        var vm = getInterfaceViewModel();
        return (vm != null) ? vm.getBiomeVariantFormatted() : "Unknown";
    }

    public java.util.Set<String> getCachedUnlockedNodes() {
        var vm = getUpgradeViewModel();
        if (vm != null) {
            return new java.util.HashSet<>(vm.getUnlockedUpgradeIds());
        }
        return Collections.emptySet();
    }

    public float getCachedPopulationCap() {
        var vm = getInterfaceViewModel();
        if (vm != null) {
            try {
                String disp = vm.getPopulationDisplay(); // "5/10"
                if (disp.contains("/")) {
                    return Float.parseFloat(disp.split("/")[1].trim());
                }
            } catch (Exception e) {
            }
        }
        return 10f; // Default cap
    }

    /**
     * NEW: Gets the complete resource view-model containing all display data.
     * This provides access to overall town status and economic trends.
     * 
     * @return The complete view-model, or null if not available
     */
    public com.quackers29.businesscraft.town.viewmodel.TownResourceViewModel getResourceViewModel() {
        if (menu != null) {
            net.minecraft.world.level.block.entity.BlockEntity be = menu.getBlockEntity();
            if (be instanceof com.quackers29.businesscraft.block.entity.TownInterfaceEntity entity) {
                return entity.getVmCache().get(com.quackers29.businesscraft.town.viewmodel.TownResourceViewModel.class);
            }
        }
        return null;
    }

    /**
     * NEW: Gets the complete production view-model containing all production recipe
     * display data.
     * This eliminates client-side ProductionRegistry access and config file
     * reading.
     *
     * @return The complete production view-model, or null if not available
     */
    public com.quackers29.businesscraft.town.viewmodel.ProductionStatusViewModel getProductionViewModel() {
        if (menu != null) {
            net.minecraft.world.level.block.entity.BlockEntity be = menu.getBlockEntity();
            if (be instanceof com.quackers29.businesscraft.block.entity.TownInterfaceEntity entity) {
                return entity.getVmCache().get(com.quackers29.businesscraft.town.viewmodel.ProductionStatusViewModel.class);
            }
        }
        return null;
    }

    /**
     * NEW: Gets the complete upgrade view-model containing all upgrade display
     * data.
     * This eliminates client-side UpgradeRegistry access and config file reading.
     *
     * REPLACES:
     * - UpgradeRegistry.get() calls in ProductionTab (lines 159, 174)
     * - UpgradeRegistry.getAll() calls in ProductionTab (line 174)
     * - Client-side research speed calculations (lines 155-172 in ProductionTab)
     * - Client-side cost multiplier calculations (lines 253-310 in ProductionTab)
     * - getCachedResearchSpeed() calculations (above)
     * - getResearchSpeedTooltip() calculations (above)
     *
     * @return The complete upgrade view-model, or null if not available
     */
    public com.quackers29.businesscraft.town.viewmodel.UpgradeStatusViewModel getUpgradeViewModel() {
        if (menu != null) {
            net.minecraft.world.level.block.entity.BlockEntity be = menu.getBlockEntity();
            if (be instanceof com.quackers29.businesscraft.block.entity.TownInterfaceEntity entity) {
                return entity.getVmCache().get(com.quackers29.businesscraft.town.viewmodel.UpgradeStatusViewModel.class);
            }
        }
        return null;
    }

    /**
     * NEW: Gets the town interface view-model containing all main overview display
     * data.
     * Replaces client-side fallbacks in TownInterfaceMenu.
     *
     * @return The view-model, or null if not available
     */
    public com.quackers29.businesscraft.town.viewmodel.TownInterfaceViewModel getInterfaceViewModel() {
        if (menu != null) {
            net.minecraft.world.level.block.entity.BlockEntity be = menu.getBlockEntity();
            if (be instanceof com.quackers29.businesscraft.block.entity.TownInterfaceEntity entity) {
                return entity.getVmCache().get(com.quackers29.businesscraft.town.viewmodel.TownInterfaceViewModel.class);
            }
        }
        return null;
    }

    /**
     * NEW: Gets the complete trading view-model.
     * Replaces manual stock calculations in TradeModalManager.
     *
     * @return The trading view-model, or null if not available
     */
    public static TradingViewModel getTradingViewModel() {
        // Return globally synced view-model
        return globalTradingViewModel;
    }

    // ========== Contract List View-Model Cache ==========

    /**
     * Updates the contract list cache for a specific tab.
     * Called by ContractListSyncPacket.
     */
    public static void updateContractList(String tab, List<ContractSummaryViewModel> contracts,
            int page, int pageSize, int totalCount, boolean hasMore, long serverTime) {
        contractListCache.put(tab.toLowerCase(), new ContractListCache(
                contracts, page, pageSize, totalCount, hasMore, serverTime));
    }

    /**
     * Gets the cached contract list for a tab.
     * @param tab The tab name ("auction", "active", "history")
     * @return The cache entry, or null if not cached
     */
    public static ContractListCache getContractListCache(String tab) {
        return contractListCache.get(tab.toLowerCase());
    }

    /**
     * Clears all contract list caches.
     */
    public static void clearContractListCache() {
        contractListCache.clear();
    }

    // ========== Contract Detail View-Model Cache ==========

    /**
     * Cache entry for contract detail.
     */
    public static class ContractDetailCache {
        public final ContractDetailViewModel detail;
        public final long serverTime;
        public final long cacheTime;

        public ContractDetailCache(ContractDetailViewModel detail, long serverTime) {
            this.detail = detail;
            this.serverTime = serverTime;
            this.cacheTime = System.currentTimeMillis();
        }
    }

    /**
     * Updates the contract detail cache.
     * Called by ContractDetailSyncPacket.
     */
    public static void updateContractDetail(ContractDetailViewModel detail, long serverTime) {
        contractDetailCache = new ContractDetailCache(detail, serverTime);
    }

    /**
     * Gets the cached contract detail.
     * @return The cache entry, or null if not cached
     */
    public static ContractDetailCache getContractDetailCache() {
        return contractDetailCache;
    }

    /**
     * Gets the cached contract detail view-model.
     * @return The detail, or null if not cached
     */
    public static ContractDetailViewModel getCachedContractDetail() {
        return contractDetailCache != null ? contractDetailCache.detail : null;
    }

    /**
     * Clears the contract detail cache.
     */
    public static void clearContractDetailCache() {
        contractDetailCache = null;
    }

}

