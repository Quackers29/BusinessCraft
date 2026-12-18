package com.quackers29.businesscraft.debug.production;

import com.google.gson.Gson;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.components.RecipeTransactions;
import com.quackers29.businesscraft.world.BiomeEffects;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CatalogTest {
    private ProductionTestEnv env;
    private Object tags;
    private Object effects;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setup(@TempDir Path root) {
        tags = RegistryFields.get(BiomeRegistry.class, "tagLookup");
        effects = RegistryFields.get(BiomeEffects.class, "ROWS");
        env = ProductionTestEnv.install(root);
        ProductionConfig.get().enabled = true;
        ProductionConfig.get().speedMultiplier = 1;
        ResearchConfig.get().enabled = true;
        BiomeRegistry.useTagTable(SimBiomeTags.VANILLA);
    }

    @AfterEach
    void close() {
        RegistryFields.set(BiomeRegistry.class, "tagLookup", tags);
        RegistryFields.set(BiomeEffects.class, "ROWS", effects);
        env.close();
    }

    private static void export(BusinessCraftCatalog catalog, String file) throws IOException {
        String output = System.getProperty("businesscraft.configEvidence");
        if (output != null) catalog.write(Path.of(output, file));
    }

    @Test
    void bundledRegistries() throws IOException {
        env.loadBundledRegistries();
        var catalog = BusinessCraftCatalog.capture();
        assertEquals(catalog.rules.size(), catalog.rules.stream().map(BusinessCraftCatalog.Rule::id).distinct().count());
        assertFalse(catalog.starts.isEmpty(), "No kit variants loaded");
        export(catalog, "catalog.json");
        var results = RecipeTransactions.verifyLoaded();
        String output = System.getProperty("businesscraft.configEvidence");
        if (output != null) Files.writeString(Path.of(output, "transactions.json"), new Gson().toJson(results));
    }

    @Test
    void discoverAddedRecipeAndExecuteItAcrossReload() throws IOException {
        String header = "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n";
        String loop = "loop,Loop,1,tools:1,,tools:2,craft,\n";
        env.writeCsv("items.csv", "item_id,display_name,mc_item_id,equivalents,base_price\n"
                + "wood,Wood,minecraft:oak_log,,1\nfood,Food,minecraft:apple,,1\n"
                + "tools,Tools,minecraft:grindstone,,1\nmoney,Money,minecraft:emerald,,1\n");
        env.writeCsv("tourist_trades.csv", "list,deal_id,cost_item,cost_count,result_item,result_count,min_level\n");
        env.writeCsv("productions.csv", header + loop);
        env.writeNeeds("diet,Diet,100,20,tools:1=8;food:1=2,starve\n");
        env.writeCsv("upgrades.csv",
                "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects\n"
                + "starter,test,Start,,,Kit,0,,stat:storage_cap_all:100;unlock:loop;grant:gift\n"
                + "gift,test,Gift,,starter,Gift,1,,stat:wu_cap:5\n"
                + "builder,test,Builder,,gift,New method,1,wood:2,unlock:local\n"
                + "cycle_a,test,A,,cycle_b,Wait,1,,stat:test:1\n"
                + "cycle_b,test,B,,cycle_a,Wait,1,,stat:test:1\n");
        env.writeCsv("kits.csv", "kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values\n"
                + "example,Example,Test,minecraft:plains,1,starter,wood:5;food:1\n");
        env.writeCsv("biomes.csv", "biome_ids,display_name,effects\n");
        env.loadBundledRegistries();
        var before = BusinessCraftCatalog.capture();
        assertFalse(before.facts.containsKey("recipe:local"));
        export(before, "fixture-before.json");

        env.writeCsv("productions.csv", header + loop + "local,Local,0.1,wood:3,,tools:2,craft,\n");
        ProductionRegistry.load();
        var after = BusinessCraftCatalog.capture();
        assertTrue(after.facts.containsKey("recipe:local"));
        assertTrue(after.starts.get(0).given().contains("upgrade:gift"));
        export(after, "fixture-after.json");
        assertEquals(2, RecipeTransactions.verifyLoaded().get("local").cases());

        Town town = new Town(new UUID(0, 20), BlockPos.ZERO, "Fixture");
        TownManager.applyStartingKit(town, BiomeRegistry.getAllKits().get(0));
        assertEquals(5, town.getResourceCount("wood"));
        town.getUpgrades().startResearch("builder");
        assertEquals("builder", town.getUpgrades().getCurrentResearchNode());
        assertEquals(3, town.getResourceCount("wood"));
        town = TownCodec.read(TownCodec.write(town));
        town.getUpgrades().completeResearch();
        assertEquals(1, town.getUpgrades().getUpgradeLevel("builder"));
        for (int tick = 0; tick < 120; tick++) town.getProduction().tick();
        assertEquals(0, town.getResourceCount("wood"));
        assertEquals(2, town.getResourceCount("tools"));
        Town restored = TownCodec.read(TownCodec.write(town));
        assertEquals(2, restored.getResourceCount("tools"));
        assertNull(restored.getUpgrades().getCurrentResearchNode());
    }
}
