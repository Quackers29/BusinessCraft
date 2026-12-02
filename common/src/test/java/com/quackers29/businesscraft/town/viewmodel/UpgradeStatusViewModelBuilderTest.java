package com.quackers29.businesscraft.town.viewmodel;

import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpgradeStatusViewModelBuilderTest extends ViewModelBuilderFixture {

    private UpgradeStatusViewModel build() {
        return UpgradeStatusViewModelBuilder.buildUpgradeViewModel(town);
    }

    @Test
    void aMissingTownGivesAnIdleModel() {
        UpgradeStatusViewModel vm = UpgradeStatusViewModelBuilder.buildUpgradeViewModel(null);
        assertEquals(0, vm.getUpgradeCount());
        assertEquals("Idle - No Research", vm.getCurrentResearchStatus());
    }

    @Test
    void nodesBehindPrerequisitesAreLockedUntilTheyAreMet() {
        UpgradeStatusViewModel before = build();
        assertTrue(before.getLockedUpgradeIds().contains("woodcutting_basic"));
        assertEquals("Prerequisites Missing", before.getUpgradeInfo("woodcutting_basic").getStatusText());
        assertEquals("Basic Settlement", before.getUpgradeInfo("woodcutting_basic").getPrerequisitesText());

        town.getUpgrades().unlockNode("basic_settlement");
        UpgradeStatusViewModel after = build();
        assertTrue(after.getUnlockedUpgradeIds().contains("basic_settlement"));
        assertTrue(after.getResearchableUpgradeIds().contains("woodcutting_basic"));
        assertFalse(after.getResearchableUpgradeIds().contains("basic_settlement"), "maxed");
        assertEquals("Cannot Afford", after.getUpgradeInfo("woodcutting_basic").getStatusText());

        town.addResource(Items.BREAD, 3000);
        UpgradeStatusViewModel.UpgradeDisplayInfo affordable = build().getUpgradeInfo("woodcutting_basic");
        assertEquals("Available", affordable.getStatusText());
        assertTrue(affordable.canResearch());
    }

    /** Regression: the shipped "tourism" requirement was listed as a spendable cost. */
    @Test
    void tourismIsARequirementAndNotACost() {
        UpgradeStatusViewModel.UpgradeDisplayInfo popCap = build().getUpgradeInfo("pop_cap_upgrade");
        assertEquals("Wood: 200", popCap.getCostsText());
        assertEquals("Tourism: 2", popCap.getRequirementsText());
    }

    @Test
    void currentResearchIsReportedWithItsProgress() {
        town.getUpgrades().unlockNode("basic_settlement");
        town.addResource(Items.BREAD, 3000);
        town.getUpgrades().startResearch("woodcutting_basic");

        UpgradeStatusViewModel vm = build();

        assertTrue(vm.getUpgradeInfo("woodcutting_basic").isCurrentResearch());
        assertEquals("Researching...", vm.getUpgradeInfo("woodcutting_basic").getStatusText());
        assertEquals("Researching: Woodcutting (0%)", vm.getCurrentResearchStatus());
        assertEquals("30.0 seconds", vm.getUpgradeInfo("woodcutting_basic").getResearchTimeText());
        assertEquals("Research Speed: 100%", vm.getResearchSpeedText());
    }
}
