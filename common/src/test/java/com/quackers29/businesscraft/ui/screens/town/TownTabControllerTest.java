package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.ui.screens.TownTabMemory;
import com.quackers29.businesscraft.ui.tabs.TownTab;
import net.minecraft.client.gui.GuiGraphics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownTabControllerTest {

    private static final class FakeTab implements TownTab {
        final String id;
        final List<String> events = new ArrayList<>();

        FakeTab(String id) {
            this.id = id;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public String label() {
            return id;
        }

        @Override
        public void render(GuiGraphics graphics, Area area, int mouseX, int mouseY) {
        }

        @Override
        public void refresh() {
            events.add("refresh");
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            events.add("click");
            return true;
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            events.add("drag");
            return true;
        }
    }

    private final FakeTab overview = new FakeTab("overview");
    private final FakeTab resources = new FakeTab("resources");
    private final FakeTab production = new FakeTab("production");
    private final FakeTab settings = new FakeTab("settings");

    private TownTabController controller() {
        TownTabController controller = new TownTabController(List.of(overview, resources, production, settings));
        controller.layout(100, 50, 236, 184);
        return controller;
    }

    @AfterEach
    void resetMemory() {
        TownTabMemory.reset();
    }

    @Test
    void restoresTheRememberedTab() {
        TownTabMemory.remember("production");
        TownTabController controller = controller();
        controller.restoreFromMemory();
        assertEquals("production", controller.activeId());
    }

    @Test
    void unknownRememberedTabFallsBackToOverview() {
        TownTabMemory.remember("gone");
        TownTabController controller = controller();
        controller.setActive("settings");
        controller.restoreFromMemory();
        assertEquals("overview", controller.activeId());
    }

    @Test
    void rememberActiveStoresTheSelection() {
        TownTabController controller = controller();
        controller.setActive("resources");
        controller.rememberActive();
        assertEquals("resources", TownTabMemory.get());
    }

    @Test
    void unknownIdLeavesTheSelectionAlone() {
        TownTabController controller = controller();
        assertFalse(controller.setActive("nope"));
        assertFalse(controller.setActive(null));
        assertEquals("overview", controller.activeId());
    }

    @Test
    void headerClickSelectsTheTabAndPlaysTheSound() {
        TownTabController controller = controller();
        int[] sounds = {0};
        assertTrue(controller.mouseClicked(220, 60, 0, () -> sounds[0]++));
        assertEquals("production", controller.activeId());
        assertEquals(1, sounds[0]);
        assertTrue(production.events.isEmpty(), "a header click is not passed to the tab");
    }

    @Test
    void contentClicksGoToTheSelectedTabOnly() {
        TownTabController controller = controller();
        controller.setActive("resources");
        assertTrue(controller.mouseClicked(150, 120, 0, () -> { }));
        assertEquals(List.of("click"), resources.events);
        assertTrue(overview.events.isEmpty());
        assertFalse(controller.mouseClicked(20, 20, 0, () -> { }), "outside the panel");
    }

    @Test
    void dragsReachTheSelectedTabEvenOutsideTheFrame() {
        TownTabController controller = controller();
        controller.setActive("production");
        assertTrue(controller.mouseDragged(5, 5, 0, 0, 3));
        assertEquals(List.of("drag"), production.events);
    }

    @Test
    void refreshAllReachesEveryTab() {
        TownTabController controller = controller();
        controller.refreshAll();
        for (FakeTab tab : List.of(overview, resources, production, settings)) {
            assertEquals(List.of("refresh"), tab.events);
        }
    }
}
