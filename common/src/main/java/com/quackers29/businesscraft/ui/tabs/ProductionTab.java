package com.quackers29.businesscraft.ui.tabs;

import com.quackers29.businesscraft.data.cache.TownDataCacheManager;
import com.quackers29.businesscraft.ui.grid.StatusSymbol;
import com.quackers29.businesscraft.ui.grid.UIGridBuilder;
import com.quackers29.businesscraft.ui.screens.town.TownInterfaceScreen;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

// NOTE: UpgradeRegistry import removed - UI now uses UpgradeStatusViewModel (server-authoritative)

/**
 * Production tab: the town's recipes and their state, or (switched from the
 * bottom bar) its research upgrades. Rows are rebuilt from the view-models every
 * frame; the scroll position is kept, and goes back to the top on a view switch.
 */
public class ProductionTab implements TownTab {
    /** 5 columns for the name, 2 for the status, wide enough for words such as "Starving". */
    private static final int COLUMNS = 7;
    private static final int NAME_SPAN = 5;
    private static final int STATUS_SPAN = 2;

    private enum ViewMode {
        ACTIVE, UPGRADES
    }

    private final TownInterfaceScreen parentScreen;
    private ViewMode viewMode = ViewMode.ACTIVE;
    private UIGridBuilder grid;

    public ProductionTab(TownInterfaceScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    @Override
    public String id() {
        return "production";
    }

    @Override
    public String label() {
        return "Production";
    }

    @Override
    public void handleAction(String action) {
        ViewMode next = "view_active_production".equals(action) ? ViewMode.ACTIVE
                : "view_upgrades".equals(action) ? ViewMode.UPGRADES : null;
        if (next != null && next != viewMode) {
            viewMode = next;
            if (grid != null) {
                grid.setVerticalScrollOffset(0);
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, Area area, int mouseX, int mouseY) {
        TownTabLayout.renderHeader(graphics, Minecraft.getInstance().font, TownTabLayout.header(area),
                viewMode == ViewMode.ACTIVE ? "PRODUCTION" : "UPGRADES");
        Area block = TownTabLayout.contentBelowHeader(area);
        TownTabLayout.dim(graphics, block);

        Object[] data = rows();
        String[] names = (String[]) data[0];
        Object[] progress = (Object[]) data[1];
        String[] tooltips = data.length > 2 ? (String[]) data[2] : null;

        if (grid == null) {
            grid = UIGridBuilder.create(block.x(), block.y(), block.width(), block.height(), COLUMNS)
                    .withRowHeight(16)
                    .withMargins(8, 5)
                    .withSpacing(5, 0)
                    .withBackgroundColor(UiTheme.PANEL)
                    .withBorderColor(UiTheme.BORDER)
                    .drawBorder(true);
            grid.withVerticalScrollAuto(true);
        } else {
            grid.moveTo(block.x(), block.y());
            grid.clearElements();
        }
        for (int i = 0; i < names.length; i++) {
            String tooltip = tooltips != null && i < tooltips.length ? tooltips[i] : null;
            grid.addLabelWithTooltip(i, 0, 1, NAME_SPAN, names[i], tooltip, UiTheme.AQUA);
            Object status = i < progress.length ? progress[i] : "-";
            if (status instanceof StatusSymbol symbol) {
                grid.addStatusIcon(i, NAME_SPAN, symbol);
            } else {
                grid.addLabelWithTooltip(i, NAME_SPAN, 1, STATUS_SPAN, String.valueOf(status), tooltip, UiTheme.TEXT);
            }
        }
        grid.updateTotalRows(names.length);
        grid.render(graphics, mouseX, mouseY);
    }

    /** Names, status (text or {@link StatusSymbol}) and tooltips for the current view. */
    private Object[] rows() {

        TownDataCacheManager cache = parentScreen.getCacheManager();

        List<String> names = new ArrayList<>();
        List<String> types = new ArrayList<>();
        List<Object> progress = new ArrayList<>();
        List<String> tooltipList = new ArrayList<>();

        if (viewMode == ViewMode.ACTIVE) {
            // Production Only
            // NEW: Use server-authoritative view-model directly
            var productionViewModel = cache.getProductionViewModel();

            if (productionViewModel != null) {
                if (!productionViewModel.isProductionEnabled()) {
                    names.add("Production is disabled");
                    progress.add("Off");
                    tooltipList.add("This server has town production turned off\n(production.enabled).");
                }
                for (com.quackers29.businesscraft.town.viewmodel.ProductionStatusViewModel.ProductionRecipeInfo info : productionViewModel
                        .getProductionInfo().values()) {
                    // All display strings come from server view-model
                    names.add(info.getDisplayName());

                    // Column 2: progress, or why the recipe is not advancing
                    progress.add(info.getListText());

                    // Tooltip from server string components
                    StringBuilder sb = new StringBuilder();
                    sb.append("Status: ").append(info.getStatusText()).append("\n");
                    sb.append("Progress: ").append(info.getProgressText()).append("\n\n");

                    sb.append("Inputs: ").append(info.getInputsText()).append("\n");
                    sb.append("Outputs: ").append(info.getOutputsText()).append("\n\n");

                    sb.append("Cycle Time: ").append(info.getCycleTimeText()).append("\n");
                    sb.append("Production Rate: ").append(info.getProductionRateText()).append("\n");

                    tooltipList.add(sb.toString());
                }
            } else {
                // ViewModel not yet received
                names.add("Loading production data...");
                progress.add("");
                tooltipList.add("Waiting for server...");
                return new Object[] { names.toArray(new String[0]), progress.toArray(),
                        tooltipList.toArray(new String[0]) };
            }

            if (names.isEmpty()) {
                names.add("No Active Production");
                progress.add("-");
                tooltipList.add(null);
            }
        } else {
            // Upgrades View (Research + Unlocked + Locked)
            // NEW: Use server-authoritative view-model instead of UpgradeRegistry
            var upgradeViewModel = cache.getUpgradeViewModel();

            if (upgradeViewModel == null) {
                // Fallback if view-model not yet received from server
                names.add("Loading upgrades...");
                tooltipList.add("Waiting for server data...");
                progress.add("");
                return new Object[] { names.toArray(new String[0]), progress.toArray(),
                        tooltipList.toArray(new String[0]) };
            }

            if (!upgradeViewModel.isResearchEnabled()) {
                names.add("Research is disabled");
                progress.add("Off");
                tooltipList.add("This server has town research turned off\n(research.enabled).");
            }

            // NEW: Build display from server-calculated view-model data (NO CLIENT
            // CALCULATIONS)
            // Helper to add upgrades to display
            java.util.function.BiConsumer<com.quackers29.businesscraft.town.viewmodel.UpgradeStatusViewModel.UpgradeDisplayInfo, Integer> addUpgrade = (
                    info, level) -> {
                // ALL DATA FROM SERVER VIEW-MODEL (NO CLIENT CALCULATIONS)
                String displayName = info.getDisplayName();
                if (info.isRepeatable()) {
                    displayName += " (" + level + ")";
                }
                names.add(displayName);

                // Use server-calculated status and progress
                if (info.isCurrentResearch()) {
                    int pct = (int) (info.getProgressPercentage() * 100);
                    progress.add(pct + "%");
                } else if (info.isUnlocked() && level <= info.getCurrentLevel()) {
                    progress.add(StatusSymbol.UNLOCKED);
                } else {
                    progress.add(StatusSymbol.LOCKED);
                }

                // Build tooltip from SERVER-PROVIDED STRINGS (NO CALCULATIONS)
                StringBuilder sb = new StringBuilder();
                sb.append(displayName).append("\n");

                if (info.isRepeatable()) {
                    String maxStr = (info.getMaxLevel() == -1) ? "Infinite" : String.valueOf(info.getMaxLevel());
                    sb.append("Max Level: ").append(maxStr).append("\n");
                }

                sb.append(info.getDescription()).append("\n\n");
                sb.append("Status: ").append(info.getStatusText()).append("\n");

                if (info.isCurrentResearch()) {
                    sb.append("Progress: ").append(info.getProgressText()).append("\n");
                }

                // All these strings are PRE-CALCULATED by server
                if (!info.getResearchTimeText().isEmpty()) {
                    sb.append("Research Time: ").append(info.getResearchTimeText());
                    if (!info.getBaseResearchTimeText().isEmpty()) {
                        sb.append(" ").append(info.getBaseResearchTimeText());
                    }
                    sb.append("\n");
                }

                if (!info.getCostsText().equals("None")) {
                    sb.append("\nCost:\n - ").append(info.getCostsText().replace(", ", "\n - ")).append("\n");
                }

                if (!info.getRequirementsText().equals("None")) {
                    sb.append("\nRequires:\n - ").append(info.getRequirementsText().replace(", ", "\n - "))
                            .append("\n");
                }

                if (!info.getPrerequisitesText().equals("None")) {
                    sb.append("\nPrerequisites: ").append(info.getPrerequisitesText()).append("\n");
                }

                // AI Score from server
                if (!info.isUnlocked() && info.getAiScore() > 0) {
                    sb.append("\nTown Priority: ").append(String.format("%.1f", info.getAiScore())).append("\n");
                }

                String effects = info.getEffectsText(level);
                if (!effects.equals("None")) {
                    sb.append("\nEffects:\n - ").append(effects.replace(", ", "\n - ")).append("\n");
                }

                tooltipList.add(sb.toString());
            };

            // Process unlocked upgrades (all levels)
            for (String nodeId : upgradeViewModel.getUnlockedUpgradeIds()) {
                var info = upgradeViewModel.getUpgradeInfo(nodeId);
                if (info == null)
                    continue;

                for (int lv = 1; lv <= info.getCurrentLevel(); lv++) {
                    addUpgrade.accept(info, lv);
                }
            }

            // Process current research
            for (String nodeId : upgradeViewModel.getResearchableUpgradeIds()) {
                var info = upgradeViewModel.getUpgradeInfo(nodeId);
                if (info != null && info.isCurrentResearch()) {
                    addUpgrade.accept(info, info.getCurrentLevel() + 1);
                    break;
                }
            }

            // Process researchable/locked upgrades (already sorted by AI score on server)
            for (String nodeId : upgradeViewModel.getResearchableUpgradeIds()) {
                var info = upgradeViewModel.getUpgradeInfo(nodeId);
                if (info != null && !info.isCurrentResearch()) {
                    addUpgrade.accept(info, info.getCurrentLevel() + 1);
                }
            }

            // Process locked upgrades (prerequisites not met)
            for (String nodeId : upgradeViewModel.getLockedUpgradeIds()) {
                var info = upgradeViewModel.getUpgradeInfo(nodeId);
                if (info != null) {
                    addUpgrade.accept(info, info.getCurrentLevel() + 1);
                }
            }

            if (names.isEmpty()) {
                names.add("No Upgrades");
                progress.add("-");
                tooltipList.add(null);
            }
        }

        // Return 2 arrays + tooltips (Names, Progress/Status, Tooltips)
        // progress is now Object[]
        return new Object[] { names.toArray(new String[0]), progress.toArray(),
                tooltipList.toArray(new String[0]) };
    }

    public boolean showcaseTooltipReady() {
        if (grid == null || grid.showcaseAnchorX() == Integer.MIN_VALUE) {
            return false;
        }
        String tooltip = grid.showcaseTooltip(0);
        return tooltip != null && !tooltip.isBlank() && !tooltip.startsWith("Waiting");
    }

    public boolean showcasePinTooltip(int row) {
        if (!showcaseTooltipReady()) {
            return false;
        }
        grid.showcaseHoverRow(row);
        return true;
    }

    public int showcaseAnchorX() {
        return grid == null ? Integer.MIN_VALUE : grid.showcaseAnchorX();
    }

    public int showcaseAnchorY() {
        return grid == null ? Integer.MIN_VALUE : grid.showcaseAnchorY();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return grid != null && grid.mouseClicked((int) mouseX, (int) mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return grid != null && grid.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return grid != null && grid.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return grid != null && grid.mouseReleased(mouseX, mouseY, button);
    }
}
