package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.menu.TownInterfaceMenu;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.ui.managers.*;
import com.quackers29.businesscraft.ui.screens.BaseTownScreen;
import com.quackers29.businesscraft.ui.util.ChangeWatcher;
import com.quackers29.businesscraft.ui.tabs.ProductionTab;
import com.quackers29.businesscraft.ui.tabs.ResourcesTab;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.packets.ui.PlayerExitUIPacket;
import net.minecraft.core.BlockPos;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import com.quackers29.businesscraft.ui.screens.platform.PlatformManagementScreenV2;
import com.quackers29.businesscraft.debug.DebugConfig;

/**
 * The Town Interface Screen showcases the BusinessCraft UI system capabilities.
 * This screen demonstrates various UI components and layouts using the enhanced
 * BCTabPanel.
 * Refactored to use dependency injection and extracted managers for better
 * separation of concerns.
 */
public class TownInterfaceScreen extends BaseTownScreen<TownInterfaceMenu>
        implements BottomButtonManager.ButtonActionHandler {

    // Manager instances specific to this screen
    private BottomButtonManager buttonManager;

    // Dependency container for coordinated functionality
    private TownScreenDependencies dependencies;

    private final ChangeWatcher<String> townNameWatcher = new ChangeWatcher<>();

    public TownInterfaceScreen(TownInterfaceMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void initializeSpecificManagers() {
        try {
            // Create dependency container with all coordinated functionality
            this.dependencies = TownScreenDependencies.create(menu, this, cacheManager);

            // Initialize managers specific to TownInterfaceScreen
            this.buttonManager = new BottomButtonManager(this);
            this.eventHandler = new TownScreenEventHandler(this, this, this.buttonManager);
            this.renderManager = new TownScreenRenderManager(this, this, this);

            DebugConfig.debug(LOGGER, DebugConfig.UI_BASE_SCREEN,
                    "TownInterfaceScreen managers initialized successfully");
        } catch (Exception e) {
            LOGGER.error("Failed to initialize TownInterfaceScreen managers", e);
            throw new RuntimeException("Screen initialization failed", e);
        }
    }

    @Override
    protected void performAdditionalInit() {
        syncBottomButtonLayout();
        buttonManager.createBottomButtonsGrid();
    }

    @Override
    protected void onTownLayoutApplied() {
        syncBottomButtonLayout();
        if (tabPanel != null && buttonManager != null) {
            buttonManager.updateBottomButtons(tabPanel.getActiveTabId());
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        // A rename arrives as a block entity update; the cached values have to be dropped for it to show.
        if (townNameWatcher.changed(menu.getTownName())) {
            invalidateCache();
        }
    }

    private void syncBottomButtonLayout() {
        buttonManager.updateScreenPosition(this.leftPos, this.topPos, this.imageWidth, this.imageHeight,
                getBottomButtonGap(), getBottomButtonRowHeight());
    }

    @Override
    protected void performAdditionalCleanup() {
        try {
            // Clean up dependencies first
            if (dependencies != null) {
                dependencies.cleanup();
                dependencies = null;
                DebugConfig.debug(LOGGER, DebugConfig.UI_BASE_SCREEN, "Dependencies cleaned up successfully");
            }

            // Send a packet to register the player exit UI to show platform indicators
            BlockPos blockPos = this.menu.getBlockPos();
            // The screen is also removed while disconnecting, when nothing can be sent.
            if (blockPos != null && this.minecraft != null && this.minecraft.getConnection() != null) {
                // Send a packet to the server to register player exit UI
                PlatformAccess.getNetworkMessages().sendToServer(new PlayerExitUIPacket(blockPos));
                DebugConfig.debug(LOGGER, DebugConfig.UI_BASE_SCREEN, "Player exit UI packet sent");
            }
        } catch (Exception e) {
            LOGGER.warn("Error during additional cleanup", e);
        }
    }

    // ===== Interface Implementations =====

    // ButtonActionHandler implementation - delegates to ButtonActionCoordinator
    @Override
    public void onEditDetails() {
        if (dependencies != null) {
            dependencies.getButtonCoordinator().handleEditDetails();
        } else {
            LOGGER.warn("Dependencies not available for onEditDetails");
        }
    }

    @Override
    public boolean isTradingEnabled() {
        return this.menu.isTradingEnabled();
    }

    private boolean showcaseHoverTrade;

    /** Renders as if the mouse were over the Trade button; a headless display ignores cursor moves. */
    public void showcaseHoverTradeButton() {
        this.showcaseHoverTrade = true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        if (showcaseHoverTrade) {
            // Centre of the first of the three Resources tab bottom buttons
            mouseX = this.leftPos + 20 + (this.imageWidth - 40) / 6;
            mouseY = this.topPos + this.imageHeight + getBottomButtonGap() + getBottomButtonRowHeight() / 2;
        }
        super.render(graphics, mouseX, mouseY, partialTicks);
    }

    @Override
    public void onTradeResources() {
        if (dependencies != null) {
            dependencies.getButtonCoordinator().handleTradeResources();
        } else {
            LOGGER.warn("Dependencies not available for onTradeResources");
        }
    }

    @Override
    public void onManageStorage() {
        if (dependencies != null) {
            dependencies.getButtonCoordinator().handleManageStorage();
        } else {
            LOGGER.warn("Dependencies not available for onManageStorage");
        }
    }

    @Override
    public void onViewVisitorHistory() {
        if (dependencies != null) {
            dependencies.getButtonCoordinator().handleViewVisitorHistory();
        } else {
            LOGGER.warn("Dependencies not available for onViewVisitorHistory");
        }
    }

    @Override
    public void onManagePlatforms() {
        if (dependencies != null) {
            dependencies.getButtonCoordinator().handleManagePlatforms();
        } else {
            openPlatformManagementScreen(); // Fallback to legacy method
        }
    }

    @Override
    public void onGenericAction(String action) {
        if (dependencies != null) {
            dependencies.getButtonCoordinator().handleGenericAction(action);
        } else {
            sendChatMessage("Action: " + action);
        }
    }

    @Override
    public void onContractBoard() {
        if (dependencies != null) {
            dependencies.getButtonCoordinator().handleContractBoard();
        } else {
            LOGGER.warn("Dependencies not available for onContractBoard");
        }
    }

    @Override
    public void onViewLeaderboard() {
        if (dependencies != null) {
            dependencies.getButtonCoordinator().handleViewLeaderboard();
        } else {
            LOGGER.warn("Dependencies not available for onViewLeaderboard");
        }
    }

    // ===== Specific Interface Implementations =====

    @Override
    public BottomButtonManager getButtonManager() {
        return buttonManager;
    }

    /**
     * Opens the platform management screen
     * This method is used by tab implementations.
     */
    public void openPlatformManagementScreen() {
        // Get real platform data from the menu rather than using sample data
        List<Platform> platforms = menu.getPlatforms();

        // Create the platform management screen V2 (using BC UI framework)
        PlatformManagementScreenV2 platformScreen = new PlatformManagementScreenV2(
                menu.getBlockPos(), platforms);

        // Close this screen and open the platform screen
        // This ensures when the user navigates back from the platform screen,
        // they return to the town interface
        this.minecraft.setScreen(platformScreen);
    }

    // Helper methods to get data from the cache manager
    public String getCachedTownName() {
        return cacheManager.getCachedTownName();
    }

    public int getCachedPopulation() {
        return cacheManager.getCachedPopulation();
    }

    // Changed from private to public to allow access from tab implementations
    public Map<Item, Long> getCachedResources() {
        return cacheManager.getCachedResources();
    }

    public String getTouristString() {
        return cacheManager.getTouristString();
    }

    /**
     * Force refresh the resources tab when resource changes are detected
     * This can be called externally when resource updates occur
     */
    public void forceRefreshResourcesTab() {
        if (tabController != null) {
            Object resourcesTab = tabController.getTab("resources");
            if (resourcesTab instanceof ResourcesTab) {
                ((ResourcesTab) resourcesTab).forceRefresh();
            }
        }
    }

    /**
     * Gets the cache manager for external access
     * 
     * @return The cache manager instance
     */
    public TownDataCacheManager getCacheManager() {
        return cacheManager;
    }

    public boolean showcaseProductionTooltipReady() {
        return productionTab() != null && productionTab().showcaseTooltipReady();
    }

    public boolean showcasePinProductionTooltip(int row) {
        return productionTab() != null && productionTab().showcasePinTooltip(row);
    }

    public int showcaseProductionAnchorX() {
        ProductionTab tab = productionTab();
        return tab == null ? Integer.MIN_VALUE : tab.showcaseAnchorX();
    }

    public int showcaseProductionAnchorY() {
        ProductionTab tab = productionTab();
        return tab == null ? Integer.MIN_VALUE : tab.showcaseAnchorY();
    }

    private ProductionTab productionTab() {
        if (tabController == null) {
            return null;
        }
        Object tab = tabController.getTab("production");
        return tab instanceof ProductionTab production ? production : null;
    }

    /**
     * Invalidates the cached data and forces a refresh of all tabs.
     * Called when town data changes (e.g., after renaming) to ensure UI shows
     * updated information.
     */
    public void invalidateCache() {
        if (cacheManager != null) {
            cacheManager.invalidateCache();

            // Force refresh all tabs to show updated data
            if (tabController != null) {
                tabController.forceRefreshAllTabs();
            }
        }
    }
}
