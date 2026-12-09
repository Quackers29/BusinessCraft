package com.quackers29.businesscraft.ui.tabs;

import com.quackers29.businesscraft.ui.grid.UIGridBuilder;
import com.quackers29.businesscraft.ui.screens.town.TownInterfaceScreen;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.util.UiButtonIds;
import net.minecraft.client.gui.GuiGraphics;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Settings tab: label and button rows for town settings (today only Platforms).
 */
public class SettingsTab implements TownTab {
    private static final int ROW_HEIGHT = 26;
    private static final int ROW_GAP = 10;
    private static final int MARGIN = 10;

    private final TownInterfaceScreen parentScreen;
    private UIGridBuilder grid;
    private Area gridArea;

    public SettingsTab(TownInterfaceScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    @Override
    public String id() {
        return "settings";
    }

    @Override
    public String label() {
        return "Settings";
    }

    private Map<String, Object[]> buttons() {
        Map<String, Object[]> settingsData = new LinkedHashMap<>();
        settingsData.put("Platforms:", new Object[] {
                "Platforms",
                (Consumer<Void>) button -> pressSetPlatforms(),
                UiButtonIds.SETTINGS_SET_PLATFORMS
        });
        return settingsData;
    }

    /** Height of the button grid: one row per two buttons, capped at the content height. */
    static int gridHeight(int buttonCount, int maxHeight) {
        int rows = Math.max(1, (buttonCount + 1) / 2);
        return Math.min(maxHeight, MARGIN + rows * ROW_HEIGHT + Math.max(0, rows - 1) * ROW_GAP + MARGIN);
    }

    @Override
    public void render(GuiGraphics graphics, Area area, int mouseX, int mouseY) {
        Area block = TownTabLayout.content(area);
        TownTabLayout.dim(graphics, block);
        grid(block).render(graphics, mouseX, mouseY);
    }

    /** Built once for the block it sits in; rebuilt only when the screen is resized. */
    private UIGridBuilder grid(Area block) {
        if (grid == null || !block.equals(gridArea)) {
            Map<String, Object[]> buttons = buttons();
            grid = UIGridBuilder.createLabelButtonGrid(
                    block.x(), block.y(), block.width(), gridHeight(buttons.size(), block.height()),
                    UiTheme.TEXT, UiTheme.BUTTON, buttons)
                    .withBackgroundColor(UiTheme.PANEL)
                    .withBorderColor(UiTheme.BORDER)
                    .withMargins(15, 10)
                    .withSpacing(15, 10)
                    .drawBorder(true);
            gridArea = block;
        }
        return grid;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return grid != null && grid.mouseClicked((int) mouseX, (int) mouseY, button);
    }

    public void pressSetPlatforms() {
        parentScreen.playButtonClickSound();
        parentScreen.openPlatformManagementScreen();
    }

    public boolean showcaseInvokeButton(String elementId) {
        return grid != null && elementId != null && grid.invokeButtonById(elementId);
    }

    public List<String> showcaseButtonIds() {
        return grid == null ? List.of() : grid.buttonIds();
    }
}
