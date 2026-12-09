package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.economy.GraphCategory;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.api.DevShowcaseHooks;
import com.quackers29.businesscraft.ui.grid.UIGridBuilder;
import com.quackers29.businesscraft.ui.util.UiButtonIds;
import net.minecraft.client.gui.GuiGraphics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

/**
 * The row of buttons under the town panel; its contents follow the active tab.
 */
public class TownBottomBar {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownBottomBar.class);

    /** What the buttons do. */
    public interface Actions {
        void onEditDetails();

        void onTradeResources();

        /** Whether the server allows manual trading ({@code trading.enabled}). */
        boolean isTradingEnabled();

        void onManageStorage();

        void onViewVisitorHistory();
        void onManagePlatforms();

        void onGenericAction(String action);

        void onContractBoard();

        void onViewLeaderboard();

        /** Opens the graph screen on {@code initialCategory}. */
        void onViewGraphs(GraphCategory initialCategory);
    }

    static final String TRADING_DISABLED_TOOLTIP = "Trading is disabled in config";

    private UIGridBuilder bottomButtonsGrid;
    private final Actions actionHandler;

    // Screen positioning data
    private int screenLeftPos;
    private int screenTopPos;
    private int screenWidth;
    private int screenHeight;
    private int bottomGap = 10;
    private int bottomRowHeight = 30;

    /**
     * Creates a new bottom button manager.
     * 
     * @param actionHandler Handler for button actions
     */
    public TownBottomBar(Actions actionHandler) {
        this.actionHandler = actionHandler;
    }

    /** Where the panel sits, and the gap and height of the row below it. */
    public void updateScreenPosition(int leftPos, int topPos, int width, int height,
            int bottomGap, int bottomRowHeight) {
        this.screenLeftPos = leftPos;
        this.screenTopPos = topPos;
        this.screenWidth = width;
        this.screenHeight = height;
        this.bottomGap = bottomGap;
        this.bottomRowHeight = bottomRowHeight;
    }

    /**
     * Creates the bottom button grid with proper positioning.
     */
    public void createBottomButtonsGrid() {
        bottomButtonsGrid = newBottomGrid(2);
    }

    private int buttonPanelY() {
        return this.screenTopPos + this.screenHeight + this.bottomGap;
    }

    private UIGridBuilder newBottomGrid(int columns) {
        // Four buttons need the extra width: "Contracts" is 49px of text.
        int buttonPanelWidth = this.screenWidth - (columns >= 4 ? 16 : 40);
        int buttonPanelHeight = this.bottomRowHeight;
        int buttonPanelX = this.screenLeftPos + (this.screenWidth - buttonPanelWidth) / 2;
        int buttonPanelY = buttonPanelY();
        logBottomLayout(buttonPanelX, buttonPanelY, buttonPanelWidth, buttonPanelHeight);

        int verticalMargin = buttonPanelHeight <= 20 ? 2 : 5;
        int horizontalMargin = buttonPanelHeight <= 20 ? 3 : 5;
        int rowHeight = Math.max(8, buttonPanelHeight - (verticalMargin * 2));
        if (buttonPanelHeight > 20) {
            rowHeight = 20;
        }

        return new UIGridBuilder(buttonPanelX, buttonPanelY, buttonPanelWidth, buttonPanelHeight, 1, columns)
                .withBackgroundColor(UiTheme.PANEL)
                .withBorderColor(UiTheme.BORDER)
                .withMargins(horizontalMargin, verticalMargin)
                .withSpacing(columns >= 4 ? 4 : columns == 3 ? 10 : 20, 0)
                .withRowHeight(rowHeight);
    }

    private void logBottomLayout(int x, int y, int w, int h) {
        if (!DevShowcaseHooks.get().isShowcaseActive()) {
            return;
        }
        LOGGER.info(
                "Showcase bottom grid: panelTopPos={} imageH={} gap={} rowH={} gridY={} gridH={} gridBottom={}",
                screenTopPos, screenHeight, bottomGap, bottomRowHeight, y, h, y + h);
    }

    /**
     * Updates the bottom buttons based on the active tab.
     * 
     * @param activeTab The currently active tab ID
     */
    public void updateBottomButtons(String activeTab) {
        // Calculate button panel dimensions (must be recalculated in case window was
        // resized)
        bottomButtonsGrid = newBottomGrid(2);

        // Default to overview if no active tab
        if (activeTab == null) {
            activeTab = "overview";
        }

        // Configure buttons based on active tab
        configureButtonsForTab(activeTab);
    }

    /**
     * Configures buttons for the specified tab.
     * 
     * @param tabId The tab ID to configure buttons for
     */
    private void configureButtonsForTab(String tabId) {
        switch (tabId) {
            case "overview":
                configureOverviewButtons();
                break;

            case "resources":
                configureResourcesButtons();
                break;

            case "production":
                configureProductionButtons();
                break;

            case "settings":
                configureSettingsButtons();
                break;

            default:
                configureDefaultButtons();
                break;
        }
    }

    /**
     * Configures buttons for the Production tab.
     */
    private void configureProductionButtons() {
        bottomButtonsGrid
                .addButtonWithTooltip(0, 0, UiButtonIds.PRODUCTION, "Production",
                        "View active production processes",
                        v -> actionHandler.onGenericAction("view_active_production"), UiTheme.BUTTON)
                .addButtonWithTooltip(0, 1, UiButtonIds.UPGRADES, "Upgrades", "View town upgrades and research",
                        v -> actionHandler.onGenericAction("view_upgrades"), UiTheme.BUTTON);
    }

    /**
     * Configures buttons for the Overview tab.
     */
    private void configureOverviewButtons() {
        bottomButtonsGrid = newBottomGrid(3);
        bottomButtonsGrid
                .addButtonWithTooltip(0, 0, UiButtonIds.RANKING, "Ranking", "View town rankings",
                        v -> actionHandler.onViewLeaderboard(), UiTheme.BUTTON)
                .addButtonWithTooltip(0, 1, UiButtonIds.MAP_VIEW, "Map View",
                        "View town map with surrounding areas",
                        v -> actionHandler.onManagePlatforms(), UiTheme.BUTTON)
                .addButtonWithTooltip(0, 2, UiButtonIds.GRAPHS, "Graphs",
                        "Graph population, tourists, happiness and more over time",
                        v -> actionHandler.onViewGraphs(GraphCategory.STATS), UiTheme.BUTTON);
    }

    /**
     * Configures buttons for the Resources tab.
     */
    private void configureResourcesButtons() {
        bottomButtonsGrid = newBottomGrid(4);

        if (actionHandler.isTradingEnabled()) {
            bottomButtonsGrid.addButtonWithTooltip(0, 0, UiButtonIds.TRADE, "Trade",
                    "Trade resources with other towns", v -> actionHandler.onTradeResources(), UiTheme.BUTTON);
        } else {
            bottomButtonsGrid.addDisabledButtonWithTooltip(0, 0, UiButtonIds.TRADE, "Trade",
                    TRADING_DISABLED_TOOLTIP);
        }

        bottomButtonsGrid
                .addButtonWithTooltip(0, 1, UiButtonIds.PAYMENT, "Payment", "View payment board and rewards",
                        v -> actionHandler.onManageStorage(), UiTheme.BUTTON)
                .addButtonWithTooltip(0, 2, UiButtonIds.CONTRACTS, "Contracts", "View and manage contracts",
                        v -> actionHandler.onContractBoard(), UiTheme.GOLD)
                .addButtonWithTooltip(0, 3, UiButtonIds.GRAPHS, "Graphs", "Graph resource stock over time",
                        v -> actionHandler.onViewGraphs(GraphCategory.STOCK), UiTheme.BUTTON);
    }

    /**
     * Configures buttons for the Settings tab.
     */
    private void configureSettingsButtons() {
        bottomButtonsGrid
                .addButtonWithTooltip(0, 0, UiButtonIds.VIEW_VISITORS, "Visitor History",
                        "View history of visitors to your town",
                        v -> actionHandler.onViewVisitorHistory(), UiTheme.BUTTON)
                .addButtonWithTooltip(0, 1, UiButtonIds.EDIT_NAME, "Edit Name", "Edit town name",
                        v -> actionHandler.onEditDetails(), UiTheme.BUTTON);
    }

    /**
     * Configures default buttons for unknown tabs.
     */
    private void configureDefaultButtons() {
        bottomButtonsGrid
                .addButtonWithTooltip(0, 0, "Action 1", "Default action 1",
                        v -> actionHandler.onGenericAction("Action 1"), UiTheme.BUTTON)
                .addButtonWithTooltip(0, 1, "Action 2", "Default action 2",
                        v -> actionHandler.onGenericAction("Action 2"), UiTheme.BUTTON);
    }

    /**
     * Renders the bottom buttons grid.
     * 
     * @param graphics Graphics context
     * @param mouseX   Mouse X position
     * @param mouseY   Mouse Y position
     */
    public void render(GuiGraphics graphics, int mouseX, int mouseY) {
        if (bottomButtonsGrid != null) {
            bottomButtonsGrid.render(graphics, mouseX, mouseY);
        }
    }

    /**
     * Handles mouse clicks on the bottom buttons.
     * 
     * @param mouseX Mouse X position
     * @param mouseY Mouse Y position
     * @param button Mouse button
     * @return True if the click was handled
     */
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (bottomButtonsGrid != null && button == 0) {
            return bottomButtonsGrid.mouseClicked(mouseX, mouseY, button);
        }
        return false;
    }

    /**
     * Gets the current bottom buttons grid.
     * 
     * @return The bottom buttons grid
     */
    public UIGridBuilder getBottomButtonsGrid() {
        return bottomButtonsGrid;
    }
}
