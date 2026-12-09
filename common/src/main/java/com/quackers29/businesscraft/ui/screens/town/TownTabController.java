package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.ui.screens.TownTabMemory;
import com.quackers29.businesscraft.ui.tabs.TownTab;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/**
 * The Town Centre tabs: their order, which one is selected, where the strip
 * sits, and input routing between the strip and the selected tab.
 */
public class TownTabController {
    private final List<TownTab> tabs;
    private String activeId;
    private int x;
    private int y;
    private int width;
    private int height;

    public TownTabController(List<TownTab> tabs) {
        if (tabs.isEmpty()) {
            throw new IllegalArgumentException("at least one tab");
        }
        this.tabs = List.copyOf(tabs);
        this.activeId = this.tabs.get(0).id();
    }

    /** Selects the remembered tab, or the first tab if that id is unknown. */
    public void restoreFromMemory() {
        if (!setActive(TownTabMemory.get())) {
            activeId = tabs.get(0).id();
        }
    }

    public void rememberActive() {
        TownTabMemory.remember(activeId);
    }

    /** Places the strip: its top-left corner and the full size including the content frame. */
    public void layout(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public List<TownTab> tabs() {
        return tabs;
    }

    public TownTab tab(String id) {
        for (TownTab tab : tabs) {
            if (tab.id().equals(id)) {
                return tab;
            }
        }
        return null;
    }

    public String activeId() {
        return activeId;
    }

    public TownTab active() {
        return tab(activeId);
    }

    /** Selects a tab by id; false (and nothing changes) for an unknown id. */
    public boolean setActive(String id) {
        if (id == null || tab(id) == null) {
            return false;
        }
        activeId = id;
        return true;
    }

    public TownTab.Area contentArea() {
        return TownTabStrip.contentArea(x, y, width, height);
    }

    public void render(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        TownTabStrip.render(graphics, font, x, y, width, height, tabs, activeId, mouseX, mouseY);
        TownTab tab = active();
        if (tab != null) {
            tab.render(graphics, contentArea(), mouseX, mouseY);
        }
    }

    /** Index of the tab header under the point, or -1. */
    public int headerAt(double mouseX, double mouseY) {
        return TownTabStrip.indexAt(x, y, width, tabs.size(), mouseX, mouseY);
    }

    /** A click on a header selects that tab; anything else goes to the selected tab. */
    public boolean mouseClicked(double mouseX, double mouseY, int button, Runnable clickSound) {
        int index = headerAt(mouseX, mouseY);
        if (index >= 0) {
            activeId = tabs.get(index).id();
            clickSound.run();
            return true;
        }
        TownTab tab = active();
        return tab != null && contentArea().contains(mouseX, mouseY) && tab.mouseClicked(mouseX, mouseY, button);
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        TownTab tab = active();
        return tab != null && tab.mouseScrolled(mouseX, mouseY, delta);
    }

    /** Drags always go to the selected tab, so a scrollbar keeps following the mouse outside the frame. */
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        TownTab tab = active();
        return tab != null && tab.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        TownTab tab = active();
        return tab != null && tab.mouseReleased(mouseX, mouseY, button);
    }

    public void refreshAll() {
        tabs.forEach(TownTab::refresh);
    }
}
