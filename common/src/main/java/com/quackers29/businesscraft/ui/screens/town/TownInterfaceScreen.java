package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.menu.TownInterfaceMenu;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.data.cache.TownDataCacheManager;
import com.quackers29.businesscraft.ui.components.containers.BCTabPanel;
import com.quackers29.businesscraft.ui.tabs.BaseTownTab;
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
 * The town screen: tabbed panel, the bottom button row, and the child screens they open.
 */
public class TownInterfaceScreen extends BaseTownScreen<TownInterfaceMenu> {

    // Rebuilt by createControllers() each time the screen is shown again
    private TownTabController tabController;
    private TownBottomBar bottomBar;
    private TownScreenActions actions;

    private final ChangeWatcher<String> townNameWatcher = new ChangeWatcher<>();

    public TownInterfaceScreen(TownInterfaceMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void createControllers() {
        this.tabController = new TownTabController(this);
        this.actions = new TownScreenActions(this);
        this.bottomBar = new TownBottomBar(actions);
    }

    @Override
    protected BCTabPanel createTabPanel() {
        return tabController.initializeTabs();
    }

    @Override
    protected void onTownLayoutApplied() {
        if (bottomBar != null) {
            syncBottomBarLayout();
            if (tabPanel != null) {
                bottomBar.updateBottomButtons(tabPanel.getActiveTabId());
            }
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

    private void syncBottomBarLayout() {
        bottomBar.updateScreenPosition(this.leftPos, this.topPos, this.imageWidth, this.imageHeight,
                getBottomButtonGap(), getBottomButtonRowHeight());
    }

    @Override
    protected void renderBottomBar(GuiGraphics graphics, int mouseX, int mouseY) {
        syncBottomBarLayout();
        bottomBar.updateBottomButtons(tabPanel.getActiveTabId());
        bottomBar.render(graphics, mouseX, mouseY);
    }

    @Override
    protected boolean clickBottomBar(double mouseX, double mouseY, int button) {
        return bottomBar != null && bottomBar.mouseClicked((int) mouseX, (int) mouseY, button);
    }

    @Override
    protected void performAdditionalCleanup() {
        try {
            if (tabController != null) {
                tabController.cleanup();
            }
            if (actions != null) {
                actions.close();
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

    public TownBottomBar getBottomBar() {
        return bottomBar;
    }

    public TownTabController getTabController() {
        return tabController;
    }

    /** The tab object behind the selected tab, or null before the tabs exist. */
    BaseTownTab activeTab() {
        if (tabPanel == null || tabController == null || tabPanel.getActiveTabId() == null) {
            return null;
        }
        return tabController.getTab(tabPanel.getActiveTabId());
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
            BaseTownTab resourcesTab = tabController.getTab("resources");
            if (resourcesTab instanceof ResourcesTab) {
                ((ResourcesTab) resourcesTab).forceRefresh();
            }
        }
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
        BaseTownTab tab = tabController.getTab("production");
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
