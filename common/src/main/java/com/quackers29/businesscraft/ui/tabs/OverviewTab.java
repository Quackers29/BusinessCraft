package com.quackers29.businesscraft.ui.tabs;

import com.quackers29.businesscraft.ui.screens.town.LabelValueList;
import com.quackers29.businesscraft.ui.screens.town.TownInterfaceScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Overview tab: the town's name, tourists, population, happiness and other
 * headline numbers as a scrollable label/value list.
 */
public class OverviewTab implements TownTab {
    private final TownInterfaceScreen parentScreen;
    private final LabelValueList list = new LabelValueList();

    public OverviewTab(TownInterfaceScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    @Override
    public String id() {
        return "overview";
    }

    @Override
    public String label() {
        return "Overview";
    }

    @Override
    public void render(GuiGraphics graphics, Area area, int mouseX, int mouseY) {
        Area block = TownTabLayout.content(area);
        TownTabLayout.dim(graphics, block);
        list.render(graphics, Minecraft.getInstance().font, block.x(), block.y(), block.width(), block.height(),
                rows(), tooltips(), mouseX, mouseY);
    }

    private Map<String, String> rows() {
        Map<String, String> overviewData = new LinkedHashMap<>();
        overviewData.put("Town Name:", parentScreen.getCachedTownName());

        overviewData.put("Tourists:", parentScreen.getTouristString());
        var ifaceVm = parentScreen.getCacheManager().getInterfaceViewModel();
        if (ifaceVm != null) {
            overviewData.put("Waiting:", ifaceVm.getWaitingTouristsSummary());
            overviewData.put("Recent arrivals:", ifaceVm.getRecentArrivalsSummary());
        }

        int totalTourists = parentScreen.getCacheManager().getCachedTotalTouristsArrived();
        overviewData.put("Tourism:", totalTourists + " visits");
        overviewData.put("Notoriety:", ifaceVm != null ? ifaceVm.getNotorietyDisplay() : "—");

        String popStr = parentScreen.getCachedPopulation() + " ("
                + (int) parentScreen.getCacheManager().getCachedPopulationCap() + ")";
        overviewData.put("Population:", popStr);

        float hap = parentScreen.getCacheManager().getCachedHappiness();
        String hapStr = String.format("%.0f%%", hap);
        if (hap >= 80)
            hapStr += " (High)";
        else if (hap <= 30)
            hapStr += " (Low)";
        else
            hapStr += " (Normal)";
        overviewData.put("Happiness:", hapStr);

        float border = parentScreen.getCacheManager().getCachedBorderRadius();
        overviewData.put("Border Radius:", String.format("%.0fm", border));

        float resSpeed = parentScreen.getCacheManager().getCachedResearchSpeed();
        overviewData.put("Research Speed:", String.format("%.0f%%", resSpeed * 100));

        String biome = parentScreen.getCacheManager().getCachedBiome();
        String variant = parentScreen.getCacheManager().getCachedBiomeVariant();
        if (!variant.equals("Unknown")) {
            overviewData.put("Biome:", variant + " (" + biome + ")");
        } else {
            overviewData.put("Biome:", biome);
        }
        return overviewData;
    }

    private Map<String, String> tooltips() {
        Map<String, String> tooltips = new HashMap<>();
        tooltips.put("Research Speed:", parentScreen.getCacheManager().getResearchSpeedTooltip());
        return tooltips;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return list.mouseScrolled(delta);
    }
}
