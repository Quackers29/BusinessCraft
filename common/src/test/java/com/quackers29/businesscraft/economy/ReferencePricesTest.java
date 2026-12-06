package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.production.ProductionRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ReferencePricesTest {
    private static final String ITEMS = "item_id,display_name,mc_item_id,equivalents,base_price\n"
            + "money,Emeralds,minecraft:emerald\n"
            + "wood,Wood,minecraft:oak_log,,\n"
            + "planks,Planks,minecraft:oak_planks,,\n"
            + "iron,Iron,minecraft:iron_ingot,,7\n";
    private static final String RECIPES = "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n"
            + "woodcutting,Woodcutting,4,,,wood:8\n"
            + "sawmill,Sawmill,10,wood:8;money:1,,planks:8\n"
            + "smelting,Smelting,100,,,iron:1\n"
            + "a,A,1,loop_b:1,,loop_a:1\n"
            + "b,B,1,loop_a:1,,loop_b:1\n";

    private ProductionTestEnv env;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp(@TempDir Path dir) throws IOException {
        env = ProductionTestEnv.install(dir);
        GlobalMarket.get().unload();
        env.writeCsv("items.csv", ITEMS);
        env.writeCsv("productions.csv", RECIPES);
        ResourceRegistry.load();
        ProductionRegistry.load();
    }

    @AfterEach
    void tearDown() {
        GlobalMarket.get().unload();
        env.close();
    }

    @Test
    void basePriceWinsOverTheRecipe() {
        assertEquals(7f, ReferencePrices.unitPrice("iron"), 1e-6f);
    }

    @Test
    void blankBasePriceIsDerivedFromRecipeEffort() {
        // 4 minutes at half an emerald each, for 8 wood
        assertEquals(0.25f, ReferencePrices.unitPrice("wood"), 1e-6f);
        // 10 minutes + 8 wood + 1 emerald, for 8 planks
        assertEquals((5f + 2f + 1f) / 8f, ReferencePrices.unitPrice("planks"), 1e-6f);
    }

    @Test
    void unknownAndLoopingResourcesHaveNoDerivedPrice() {
        assertTrue(ReferencePrices.find("minecraft:stone").isEmpty());
        assertTrue(ReferencePrices.find("loop_a").isEmpty());
        assertEquals(1f, ReferencePrices.unitPrice("loop_a"), 1e-6f);
    }

    @Test
    void anUntradedMarketPriceIsTheReferencePriceAndTradesMoveFromThere() {
        assertEquals(7f, GlobalMarket.get().getPrice("iron"), 1e-6f);
        GlobalMarket.get().recordTrade("iron", 1f, 7f);
        assertEquals(7f, GlobalMarket.get().getPrice("iron"), 1e-5f);
    }

    @Test
    void unsoldAuctionsStopAtHalfTheReferencePrice() {
        for (int i = 0; i < 200; i++) {
            GlobalMarket.get().recordFailedAuction("iron");
        }
        assertEquals(3.5f, GlobalMarket.get().getPrice("iron"), 1e-5f);

        GlobalMarket.get().setPrice("iron", 1f); // traded below the floor: not pushed back up
        GlobalMarket.get().recordFailedAuction("iron");
        assertEquals(1f, GlobalMarket.get().getPrice("iron"), 1e-5f);
    }

    @Test
    void bundledPricesFitTheSlowEconomy() {
        env.close();
        env = ProductionTestEnv.install(env.businesscraftDir().resolveSibling("bundled"));
        env.loadBundledRegistries();
        Map<String, Float> expected = Map.of("wood", 0.25f, "food", 0.2f, "planks", 1f, "iron", 2f,
                "coal", 1f, "money", 1f);
        expected.forEach((id, price) -> assertEquals(price, ReferencePrices.unitPrice(id), 1e-6f, id));
    }
}
