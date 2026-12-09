package com.quackers29.businesscraft.ui.tabs;

import net.minecraft.client.gui.GuiGraphics;

/**
 * One tab of the Town Centre screen. A tab draws itself with {@link GuiGraphics}
 * into the area it is given, in screen coordinates, and receives input in the
 * same coordinates.
 */
public interface TownTab {

    /** Where a tab draws: the inside of the tab content frame, in screen coordinates. */
    record Area(int x, int y, int width, int height) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    /** Stable id, used by tab memory and the showcase ("overview", "resources", ...). */
    String id();

    /** Text on the tab header. */
    String label();

    void render(GuiGraphics graphics, Area area, int mouseX, int mouseY);

    /** Data changed (rename, storage closed): show the new values, keeping the scroll position. */
    default void refresh() {
    }

    /** A bottom bar action meant for this tab. */
    default void handleAction(String action) {
    }

    default boolean mouseClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    default boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return false;
    }

    default boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return false;
    }

    default boolean mouseReleased(double mouseX, double mouseY, int button) {
        return false;
    }
}
