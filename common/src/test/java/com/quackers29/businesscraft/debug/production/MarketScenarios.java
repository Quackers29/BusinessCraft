package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.ContractPricing;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.components.TownProductionComponent;
import com.quackers29.businesscraft.util.BcRandom;

import java.util.List;
import java.util.Map;

import static com.quackers29.businesscraft.debug.production.SettingScenarios.*;
import static org.junit.jupiter.api.Assertions.*;

/** Keep quantities in the fixture independent of starter kits, market prices and pack timings. */
final class MarketScenarios {
    private static Setup fixture(String recipes, String needs) {
        return env -> {
            env.loadBundledItems();
            env.writeCsv("productions.csv",
                    "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n" + recipes);
            ProductionRegistry.load();
            if (!needs.isEmpty()) env.writeNeeds(needs);
        };
    }

    private static Town settlement(int cap) {
        Town town = town();
        town.getUpgrades().addFlatModifier("storage_cap_all", cap);
        town.getUpgrades().addFlatModifier("wu_cap", 100);
        town.setPopulation(10);
        return town;
    }

    private static double firstLot() {
        Town town = settlement(1000);
        TownManager manager = TownManager.createHeadless();
        try {
            BcRandom.reseed(21);
            manager.addExistingTown(town);
            ContractBoard board = ContractBoard.headless(id -> manager.getTown(id));
            manager.attachHeadlessContracts(board);
            town.addResource("wood", 500);
            town.getContracts().restoreLastContractCheckTime(-1000000L);
            town.getContracts().tick();
            var lots = board.getContracts().stream().filter(SellContract.class::isInstance)
                    .map(SellContract.class::cast).filter(c -> c.getResourceId().equals("wood")).toList();
            assertEquals(1, lots.size());
            long sold = lots.get(0).getQuantity();
            assertEquals(sold, town.getEscrowResourceCount("wood"));
            assertEquals(500 - sold, town.getResourceCount("wood"));
            return sold;
        } finally {
            TownManager.clearInstances();
            BcRandom.reset();
        }
    }

    static void addTo(List<Scenario> cases) {
        cases.add(new Scenario("cheap stock", "contracts.minSellPrice", Map.of(), "asking price",
                () -> ContractPricing.sellUnitPrice(0.01f, 1, 0), new Sample(0.25, 0.25), new Sample(0.5, 0.5)));
        cases.add(new Scenario("first listing", "contracts.maxSellQuantity",
                Map.of("contracts.enabled", true, "contracts.maxActivePerTown", 5,
                        "economy.reserveFloorLow", 10, "economy.reserveFloorHigh", 50), "lot size",
                MarketScenarios::firstLot, new Sample(10, 10), new Sample(20, 20)));
        var pressure = new Scenario("three quarters full", "contracts.distressStoragePercent",
                Map.of("economy.reserveFloorLow", 1, "economy.reserveFloorHigh", 10, "economy.distressSelling", true),
                "pressure", (VariableConditions) () -> {
                    Town town = settlement(100);
                    town.addResource("wood", 75);
                    return town.getContracts().storagePressure("wood");
                }, new Sample(50, 0.5), new Sample(80, 0));
        cases.add(pressure);
        cases.add(pressure.varyCondition("distress sale disabled", "economy.distressSelling", new Sample(false, 0)));
        cases.add(new Scenario("small warehouse", "economy.reserveMaxCapPercent",
                Map.of("economy.reserveFloorLow", 100, "economy.reserveFloorHigh", 200), "sell target",
                (VariableConditions) () -> settlement(100).getReserves().sellTarget("wood"), new Sample(50, 50), new Sample(90, 90)));

        // A 28,800 tick day gives one real minute per in-game hour.
        var consumption = new Scenario("known consumption", "economy.reserveSellHours",
                Map.of("production.dailyTickInterval", 28800, "production.speedMultiplier", 1.0,
                        "economy.reserveFloorLow", 1, "economy.reserveFloorHigh", 2,
                        "economy.reserveBuyHours", 1.0, "economy.reserveMaxCapPercent", 100),
                "sell target", (VariableConditions) () -> settlement(1000).getReserves().sellTarget("food"),
                new Sample(4.0, 40), new Sample(6.0, 60), fixture("", "diet,Food,0,1,food:1*pop=10,starve\n"));
        cases.add(consumption);
        // Four hours at ten food per minute. A half-minute hour halves the target. A higher floor overrides it.
        cases.add(consumption.varyCondition("short production day", "production.dailyTickInterval", new Sample(14400, 20)));
        cases.add(consumption.varyCondition("sell floor binds", "economy.reserveFloorHigh", new Sample(75, 75)));
        cases.add(new Scenario("two hour refill", "economy.refillHours",
                Map.of("production.dailyTickInterval", 28800, "production.speedMultiplier", 1.0,
                        "economy.reserveFloorLow", 20, "economy.reserveFloorHigh", 50,
                        "economy.reserveMaxCapPercent", 100), "urgency", () -> {
                    Town town = settlement(1000);
                    town.getUpgrades().addFlatModifier("orchard", 1);
                    assertEquals(2, town.getReserves().refillHours("food"), 1e-6);
                    return town.getReserves().urgency("food");
                }, new Sample(4.0, 0.5), new Sample(8.0, 0.25),
                fixture("orchard,Orchard,1,,,food:10,farming,\n", "")));
        cases.add(new Scenario("substitute diet", "economy.needFallbackShare",
                Map.of("production.speedMultiplier", 1.0), "food per minute", (VariableConditions) () -> {
                    Town town = settlement(1000);
                    town.getUpgrades().addFlatModifier("bakery", 1);
                    return town.getProduction().getNeedFallbackRate("food");
                }, new Sample(0.5, 0.25), new Sample(1.0, 0.5),
                fixture("bakery,Bakery,1,food:1,,rations:1,cooking,\n",
                        "diet,Food,0,20,rations:1*pop=18;food:1*pop=10,starve\n")));
        var idleWage = new Scenario("full workforce", "economy.idleWageShare",
                Map.of("production.speedMultiplier", 1.0, "production.labourAllocation", true,
                        "economy.wage", 0.0, "economy.maxWage", 1000000.0, "economy.wageSmoothing", 1.0,
                        "economy.buyWhenCheaper", false), "wage per unit of value", (VariableConditions) () -> {
                    Town town = settlement(1000);
                    town.getUpgrades().addFlatModifier("farm", 1);
                    town.setWorkUnits(100);
                    var prod = town.getProduction();
                    double best = prod.valuePerWorkUnit(ProductionRegistry.get("farm"));
                    assertTrue(best > 0 && Double.isFinite(best));
                    for (int i = 0; i < 20; i++) prod.tick();
                    return prod.getShadowWage() / best;
                }, new Sample(0.25, 0.25), new Sample(0.5, 0.5),
                fixture("farm,Farm,1,wu:1,,food:8,farming,2\n", ""));
        cases.add(idleWage);
        // Starting at zero, the first step covers 40% of the distance to a quarter of the best value.
        cases.add(idleWage.varyCondition("first wage update", "economy.wageSmoothing", new Sample(0.4, 0.1)));
        var restoredWage = new Scenario("stored wage floor", "economy.wage",
                Map.of("economy.maxWage", 10.0), "emeralds per work unit", (VariableConditions) () -> {
                    var production = town().getProduction();
                    production.restoreShadowWage(2);
                    return production.getShadowWage();
                }, new Sample(1.0, 2), new Sample(3.0, 3));
        cases.add(restoredWage);
        cases.add(restoredWage.varyCondition("stored wage ceiling", "economy.maxWage", new Sample(1.5, 1.5)));
        cases.add(new Scenario("emergency supply", "economy.upkeepEmergencyHours",
                Map.of("production.dailyTickInterval", 28800, "production.speedMultiplier", 1.0,
                        "production.labourAllocation", true, "economy.reserveFloorLow", 0,
                        "economy.reserveBuyHours", 1.0, "economy.wage", 10.0, "economy.maxWage", 100.0,
                        "economy.makeOrBuyMargin", 1.0, "economy.buyWhenCheaper", true), "produce locally", () -> {
                    Town town = settlement(1000);
                    town.getUpgrades().addFlatModifier("farm", 1);
                    town.setWorkUnits(50);
                    town.addResource("food", 20);
                    assertEquals(2, town.getReserves().reserveHours("food"), 1e-6);
                    var state = town.getProduction().getRecipeStatus(ProductionRegistry.get("farm")).state();
                    if (state == TownProductionComponent.RecipeState.RUNNING) return 1;
                    assertEquals(TownProductionComponent.RecipeState.CHEAPER_TO_BUY, state);
                    return 0;
                }, new Sample(1.0, 0), new Sample(3.0, 1),
                fixture("farm,Farm,1,wu:40,,food:1,farming,2\n", "diet,Food,0,1,food:1*pop=10,starve\n")));
    }
}
