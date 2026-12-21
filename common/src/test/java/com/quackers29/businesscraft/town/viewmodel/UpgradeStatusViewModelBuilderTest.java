package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.config.ResearchConfig;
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
    void aSplitCostIsOnlyAvailableWhenTheTownCanPayEveryLine() throws Exception {
        env.writeCsv("upgrades.csv", "node_id,category,display_name,repeat,prereq_nodes,benefit_description,"
                + "research_minutes,required_items,effects\n"
                + "homes,general,Homes,,,d,1,wood:2;wood:3,stat:pop_cap:100\n");
        UpgradeRegistry.load();
        town.addResource("wood", 3);
        assertFalse(build().getUpgradeInfo("homes").canResearch());
        assertEquals("Cannot Afford", build().getUpgradeInfo("homes").getStatusText());
        town.addResource("wood", 2);
        assertTrue(build().getUpgradeInfo("homes").canResearch());
    }

    @Test
    void aTownWithNothingUnderResearchIsWaitingForResources() {
        assertEquals("Idle - waiting for resources", build().getCurrentResearchStatus());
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
        assertEquals("40 min", vm.getUpgradeInfo("woodcutting_basic").getResearchTimeText());
        assertEquals("Research Speed: 100%", vm.getResearchSpeedText());
    }

    @Test
    void repeatableUpgradesShowWhatEachLevelAdds() {
        town.getUpgrades().unlockNode("basic_settlement");
        town.getUpgrades().unlockNode("cap_upgrade");

        UpgradeStatusViewModel.UpgradeDisplayInfo cap = build().getUpgradeInfo("cap_upgrade");

        assertEquals("Storage for every resource: +4K", cap.getEffectsText(1));
        assertEquals("Storage for every resource: +4.8K (total +8.8K)", cap.getEffectsText(2));
        assertEquals(cap.getEffectsText(2), cap.getEffectsText(), "headline is the next level");
    }

    @Test
    void aCompoundingEffectThatReplacesItsValueShowsOnlyTheIncrease() {
        town.getUpgrades().unlockNode("basic_settlement");
        town.getUpgrades().unlockNode("border_expansion");
        town.getUpgrades().unlockNode("border_expansion");

        UpgradeStatusViewModel.UpgradeDisplayInfo border = build().getUpgradeInfo("border_expansion");

        assertEquals("Border radius: +2, Unlocks Expand Border", border.getEffectsText(1));
        assertEquals("Border radius: +4 (total +8)", border.getEffectsText());
    }

    @Test
    void unlocksGrantsAndSpeedsReadAsText() {
        String settlement = build().getUpgradeInfo("basic_settlement").getEffectsText();
        assertTrue(settlement.contains("Unlocks Work Units"), settlement);
        assertTrue(settlement.contains("Grants Farming"), settlement);
        assertTrue(settlement.contains("Population Cap: +100"), settlement);
        assertEquals("Farming speed: +50%", build().getUpgradeInfo("farming_advanced").getEffectsText());
        assertEquals("Research speed: +25%", build().getUpgradeInfo("research_basic").getEffectsText());
    }

    @Test
    void aMaxedUpgradeDescribesItsLastLevel() {
        town.getUpgrades().unlockNode("basic_settlement");
        town.getUpgrades().unlockNode("woodcutting_basic");

        assertEquals("Unlocks Woodcutting", build().getUpgradeInfo("woodcutting_basic").getEffectsText());
    }

    /** The screen and the payment agree on which cost lines are only requirements. */
    @Test
    void requirementsAreCheckedButNeverSpent() throws Exception {
        env.writeCsv("upgrades.csv", "node_id,category,display_name,repeat,prereq_nodes,benefit_description,"
                + "research_minutes,required_items,effects\n"
                + "homes,general,Homes,,,d,1,wood:200;pop:3,stat:pop_cap:100\n");
        UpgradeRegistry.load();
        town.setPopulation(5);
        town.addResource("wood", 200);

        assertEquals("Population: 3", build().getUpgradeInfo("homes").getRequirementsText());
        town.getUpgrades().startResearch("homes");

        assertEquals("homes", town.getUpgrades().getCurrentResearchNode());
        assertEquals(0, town.getResourceCount("wood"));
        assertEquals(5, town.getPopulation());
    }

    @Test
    void withResearchOffOnlyHeldUpgradesAreListed() {
        town.getUpgrades().unlockNode("basic_settlement");
        ResearchConfig.get().enabled = false;

        UpgradeStatusViewModel vm = build();

        assertFalse(vm.isResearchEnabled());
        assertTrue(vm.getUnlockedUpgradeIds().contains("basic_settlement"));
        assertTrue(vm.getResearchableUpgradeIds().isEmpty());
        assertTrue(vm.getLockedUpgradeIds().isEmpty());
        assertEquals("Research disabled", vm.getCurrentResearchStatus());
    }
}
