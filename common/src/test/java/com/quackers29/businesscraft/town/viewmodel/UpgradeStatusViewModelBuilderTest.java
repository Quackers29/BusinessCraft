package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.production.UpgradeRegistry;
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

        town.addResource("food", 3000);
        UpgradeStatusViewModel.UpgradeDisplayInfo affordable = build().getUpgradeInfo("woodcutting_basic");
        assertEquals("Available", affordable.getStatusText());
        assertTrue(affordable.canResearch());
    }

    /** Regression: a "tourism" requirement was listed as a spendable cost. */
    @Test
    void tourismIsARequirementAndNotACost() throws Exception {
        env.writeCsv("upgrades.csv", "node_id,category,display_name,repeat,prereq_nodes,benefit_description,"
                + "research_minutes,required_items,effects\n"
                + "homes,general,Homes,,,d,1,wood:200;tourism:2,stat:pop_cap:100\n");
        UpgradeRegistry.load();

        UpgradeStatusViewModel.UpgradeDisplayInfo popCap = build().getUpgradeInfo("homes");
        assertEquals("Wood: 200", popCap.getCostsText());
        assertEquals("Tourism: 2", popCap.getRequirementsText());
    }

    @Test
    void currentResearchIsReportedWithItsProgress() {
        town.getUpgrades().unlockNode("basic_settlement");
        town.addResource("food", 3000);
        town.getUpgrades().startResearch("woodcutting_basic");

        UpgradeStatusViewModel vm = build();

        assertTrue(vm.getUpgradeInfo("woodcutting_basic").isCurrentResearch());
        assertEquals("Researching...", vm.getUpgradeInfo("woodcutting_basic").getStatusText());
        assertEquals("Researching: Woodcutting (0%)", vm.getCurrentResearchStatus());
        assertEquals("40.0 minutes", vm.getUpgradeInfo("woodcutting_basic").getResearchTimeText());
        assertEquals("Research Speed: 100%", vm.getResearchSpeedText());
    }
}
