package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.components.containers.BCTabPanel;
import com.quackers29.businesscraft.ui.tabs.BaseTownTab;
import com.quackers29.businesscraft.ui.tabs.OverviewTab;
import com.quackers29.businesscraft.ui.tabs.ResourcesTab;
import com.quackers29.businesscraft.ui.tabs.ProductionTab;
import com.quackers29.businesscraft.ui.tabs.SettingsTab;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * Manages tab creation, life cycle, and configuration for the Town Interface.
 */
public class TownTabController {

    private final TownInterfaceScreen screen;
    private BCTabPanel tabPanel;

    // Tab instances for lifecycle management
    private OverviewTab overviewTab;
    private ResourcesTab resourcesTab;
    private ProductionTab productionTab;
    private SettingsTab settingsTab;

    TownTabController(TownInterfaceScreen screen) {
        this.screen = screen;
    }

    /**
     * Initializes the tab panel and all tabs.
     * 
     * @return The configured tab panel
     */
    public BCTabPanel initializeTabs() {
        // Create and configure the tab panel
        createTabPanel();

        // Create all tabs
        createAllTabs();

        // Set default active tab
        setDefaultActiveTab();

        // Initialize the tab panel
        initializeTabPanel();

        return tabPanel;
    }

    /**
     * Creates and configures the tab panel with proper dimensions and styling.
     */
    private void createTabPanel() {
        // Calculate screen dimensions and padding
        int screenPadding = screen.getScreenPadding();
        int screenContentWidth = screen.getImageWidth() - (screenPadding * 2);
        int screenContentHeight = screen.getImageHeight() - (screenPadding * 2);

        // Create tab panel with proper dimensions, positioned with padding
        this.tabPanel = new BCTabPanel(screenContentWidth, screenContentHeight, 20);
        this.tabPanel.position(
                screen.getLeftPos() + screenPadding,
                screen.getTopPos() + screenPadding);

        // Set tab styling with theme colors
        this.tabPanel.withTabStyle(UiTheme.BUTTON, UiTheme.SECTION, UiTheme.TEXT)
                .withTabBorder(true, UiTheme.BORDER)
                .withContentStyle(UiTheme.PANEL, UiTheme.BORDER);
    }

    /**
     * Creates all tab instances and adds them to the tab panel.
     */
    private void createAllTabs() {
        // Calculate tab content dimensions
        int tabWidth = this.tabPanel.getWidth();
        int tabHeight = this.tabPanel.getHeight() - 20; // Account for tab header

        // Create and configure each tab
        createOverviewTab(tabWidth, tabHeight);
        createResourcesTab(tabWidth, tabHeight);
        createProductionTab(tabWidth, tabHeight);
        createSettingsTab(tabWidth, tabHeight);
    }

    /**
     * Generic method to create and configure a tab.
     * 
     * @param tabId       The tab identifier
     * @param tabTitle    The tab display title
     * @param tabInstance The tab instance to configure
     */
    private void createTab(String tabId, String tabTitle, BaseTownTab tabInstance) {
        // Initialize the tab
        tabInstance.init(screen::addRenderableWidget);

        // Add the tab to the tab panel
        tabPanel.addTab(tabId, Component.literal(tabTitle), tabInstance.getPanel());
    }

    /**
     * Creates and configures the Overview tab.
     */
    private void createOverviewTab(int width, int height) {
        overviewTab = new OverviewTab(screen, width, height);
        createTab("overview", "Overview", overviewTab);
    }

    /**
     * Creates and configures the Resources tab.
     */
    private void createResourcesTab(int width, int height) {
        resourcesTab = new ResourcesTab(screen, width, height);
        createTab("resources", "Resources", resourcesTab);
    }

    /**
     * Creates and configures the Production tab.
     */
    private void createProductionTab(int width, int height) {
        productionTab = new ProductionTab(screen, width, height);
        createTab("production", "Production", productionTab);
    }

    /**
     * Creates and configures the Settings tab.
     */
    private void createSettingsTab(int width, int height) {
        settingsTab = new SettingsTab(screen, width, height);
        createTab("settings", "Settings", settingsTab);
    }

    /**
     * Sets the default active tab to Overview.
     */
    private void setDefaultActiveTab() {
        // Make sure Overview is the default active tab
        if (this.tabPanel.getActiveTabId() == null) {
            this.tabPanel.setActiveTab("overview");
        }
    }

    /**
     * Initializes the tab panel with widget registration.
     */
    private void initializeTabPanel() {
        // Initialize the tab panel
        this.tabPanel.init(screen::addRenderableWidget);
    }

    /**
     * Gets a specific tab instance by ID.
     * 
     * @param tabId The tab ID
     * @return The tab instance, or null if not found
     */
    public BaseTownTab getTab(String tabId) {
        switch (tabId) {
            case "overview":
                return overviewTab;
            case "resources":
                return resourcesTab;
            case "production":
                return productionTab;
            case "settings":
                return settingsTab;
            default:
                return null;
        }
    }

    /**
     * Forces a refresh of all tabs.
     * Useful when data has changed and all tabs need to update their display.
     */
    public void forceRefreshAllTabs() {
        // Refresh overview tab
        if (overviewTab != null) {
            overviewTab.update();
        }

        // Refresh resources tab
        if (resourcesTab != null) {
            resourcesTab.forceRefresh();
        }

        // Refresh production tab
        if (productionTab != null) {
            productionTab.update();
        }

        // Refresh settings tab
        if (settingsTab != null) {
            settingsTab.update();
        }
    }

    /**
     * Cleans up tab resources when the screen is closed.
     */
    public void cleanup() {
        // Clean up tab instances
        overviewTab = null;
        resourcesTab = null;
        productionTab = null;
        settingsTab = null;

        tabPanel = null;
    }
}
