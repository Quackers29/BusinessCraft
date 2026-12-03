package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.town.viewmodel.TownInterfaceViewModel.Status;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownInterfaceViewModelBuilderTest extends ViewModelBuilderFixture {

    private TownInterfaceViewModel build() {
        return TownInterfaceViewModelBuilder.build(town, null);
    }

    @Test
    void aMissingTownGivesAnUnavailableModel() {
        TownInterfaceViewModel vm = TownInterfaceViewModelBuilder.build(null, null);
        assertEquals("-/-", vm.getPopulationDisplay());
        assertEquals(Status.CRITICAL, vm.getPopulationStatus());
        assertEquals("Town Data Unavailable", vm.getPrimaryWarning());
        assertTrue(vm.hasWarning());
        assertFalse(vm.isSpawningEnabled());
    }

    @Test
    void namesAndBiomesAreFormattedForDisplay() {
        town.setBiome("minecraft:snowy_plains");
        town.setBiomeVariant("");
        TownInterfaceViewModel vm = build();
        assertEquals("Viewton", vm.getTownName());
        assertEquals("Snowy Plains", vm.getBiomeFormatted());
        assertEquals("Standard", vm.getBiomeVariantFormatted());
        assertEquals("—", vm.getWaitingTouristsSummary(), "no server level, no summary");
    }

    @Test
    void populationUsesTheBaselineCapAndFlagsEmptyAndFullTowns() {
        town.setPopulation(3);
        assertEquals("3 / 5", build().getPopulationDisplay());
        assertEquals(Status.NORMAL, build().getPopulationStatus());

        town.setPopulation(5);
        assertEquals(Status.WARNING, build().getPopulationStatus());

        town.setPopulation(0);
        assertEquals(Status.CRITICAL, build().getPopulationStatus());
        assertEquals("No Population!", build().getPrimaryWarning());
    }

    @Test
    void figuresCarryTheNumbersBehindTheDisplayStrings() {
        town.setPopulation(3);
        town.setHappiness(64.6f);
        TownInterfaceViewModel.Figures figures = build().getFigures();

        assertEquals(3, figures.population());
        assertEquals(5, figures.populationCap());
        assertEquals(64.6f, figures.happiness());
        assertEquals(town.getTouristCount(), figures.tourists());
        assertEquals(town.getMaxTourists(), figures.maxTourists());
        assertEquals(town.getWorkUnits(), figures.workUnits());
        assertEquals(town.getWorkUnitCap(), figures.workUnitCap());
    }

    @Test
    void happinessStatusFollowsItsBands() {
        float[] values = { 10f, 40f, 65f, 95f };
        Status[] expected = { Status.CRITICAL, Status.WARNING, Status.NORMAL, Status.INFO };
        for (int i = 0; i < values.length; i++) {
            town.setHappiness(values[i]);
            assertEquals(expected[i], build().getHappinessStatus(), "happiness " + values[i]);
        }
        assertEquals("95%", build().getHappinessDisplay());
    }
}
