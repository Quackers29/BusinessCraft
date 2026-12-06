package com.quackers29.businesscraft.world;

import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** K2: {@code #tag} biome entries, and zero weights that used to crash kit selection. */
class BiomeRegistryTest {

    private static final String HEADER =
            "kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values\n";

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(tempDir);
        BiomeRegistry.setTagLookup((biome, tag) -> tag.toString().equals("minecraft:is_forest")
                && (biome.equals("minecraft:forest") || biome.equals("mod:redwoods")));
    }

    @AfterEach
    void tearDown() {
        BiomeRegistry.setTagLookup(null);
        env.close();
    }

    private void load(String rows) throws Exception {
        env.writeCsv("kits.csv", HEADER + ProductionTestEnv.kitRows(rows));
        BiomeRegistry.load();
    }

    @Test
    void tagFirstRowIsData_notAComment() throws Exception {
        load("# a comment, with a comma\n#minecraft:is_forest,lumber,Lumber,d,10,,pop:8\n");

        assertTrue(ValidationReport.current().isClean(), ValidationReport.current().lines().toString());
        assertEquals(1, BiomeRegistry.getAllKits().size());
        assertEquals("Lumber", BiomeRegistry.get("mod:redwoods").variantName);
        assertNull(BiomeRegistry.get("minecraft:desert"));
    }

    /** A chosen kit is found by name alone and keeps the first plain biome it is listed for. */
    @Test
    void kitsAreFoundByNameWithTheirHomeBiome() throws Exception {
        load("#minecraft:is_forest;minecraft:desert,o,Oasis,d,10,,\n*,s,Standard,d,10,,\n"
                + "#minecraft:is_forest,l,Lumber,d,10,,\n");

        assertEquals("minecraft:desert", BiomeRegistry.homeBiome(BiomeRegistry.findByName("Oasis")));
        assertNull(BiomeRegistry.homeBiome(BiomeRegistry.findByName("Standard")));
        assertNull(BiomeRegistry.homeBiome(BiomeRegistry.findByName("Lumber")));
        assertNull(BiomeRegistry.findByName("Missing"));
    }

    @Test
    void tagKitsAreFoundByNameForTheirBiomes() throws Exception {
        load("minecraft:plains,a,Camp,d,10,,pop:3\n#minecraft:is_forest,b,Camp,d,10,,pop:8\n");

        assertEquals(8f, BiomeRegistry.findExactKit("minecraft:forest", "Camp").startingValues.get("pop"));
        assertEquals(3f, BiomeRegistry.findExactKit("minecraft:plains", "Camp").startingValues.get("pop"));
        assertNull(BiomeRegistry.findExactKit("minecraft:desert", "Camp"));
    }

    @Test
    void aKitMatchingByIdAndTagIsOneCandidate() throws Exception {
        load("minecraft:forest;#minecraft:is_forest,b,Camp,d,10,,\n");

        assertEquals(1, BiomeRegistry.getAllKits().size());
        assertEquals("Camp", BiomeRegistry.get("minecraft:forest").variantName);
    }

    @Test
    void allZeroWeights_returnNullInsteadOfCrashing() throws Exception {
        load("minecraft:plains,a,A,d,0,,\n*,b,B,d,0,,\n");

        assertNull(BiomeRegistry.get("minecraft:plains"));
    }

    @Test
    void zeroAndNegativeWeightKitsAreNeverChosen() throws Exception {
        load("minecraft:plains,a,A,d,0,,\nminecraft:plains,n,N,d,-5,,\n*,b,B,d,1,,\n");

        for (int i = 0; i < 20; i++) {
            assertEquals("B", BiomeRegistry.get("minecraft:plains").variantName);
        }
    }

    @Test
    void bundledForestKitsUseTheForestTag() {
        BiomeRegistry.load();

        assertNotNull(BiomeRegistry.findExactKit("mod:redwoods", "Mystic Glade"));
        assertNull(BiomeRegistry.findExactKit("minecraft:plains", "Mystic Glade"));
    }
}
