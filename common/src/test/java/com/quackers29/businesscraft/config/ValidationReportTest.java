package com.quackers29.businesscraft.config;

import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** M2.2: one report holds every CSV problem of a load, split into errors and warnings. */
class ValidationReportTest {

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void issuesDescribeTheirPlaceAndSeverity() {
        ValidationReport report = new ValidationReport();
        assertTrue(report.isClean());

        report.error("a.csv", "header is wrong");
        report.warning("b.csv", 4, "odd");
        report.error("c.csv", "node", "broken");

        assertEquals(List.of("a.csv: header is wrong", "b.csv line 4: odd", "c.csv [node]: broken"), report.lines());
        assertEquals(2, report.errors().size());
        assertEquals(1, report.warnings().size());
        assertEquals("2 error(s), 1 warning(s)", report.summary());
        assertFalse(report.isClean());
    }

    @Test
    void resetStartsAnEmptyCurrentReport_andLeavesTheOldOneIntact() {
        ValidationReport first = ValidationReport.reset();
        first.error("a.csv", "x");

        ValidationReport second = ValidationReport.reset();

        assertSame(second, ValidationReport.current());
        assertTrue(second.isClean());
        assertEquals(1, first.issues().size());
        ValidationReport.reset();
    }

    @Test
    void oneReportCollectsLoaderAndCrossCheckProblemsFromAllFourFiles(@TempDir Path dir) throws Exception {
        try (ProductionTestEnv env = ProductionTestEnv.install(dir)) {
            env.writeCsv("items.csv", "item_id,display_name,mc_item_id\nwood,Wood,minecraft:oak_log\n");
            env.writeCsv("productions.csv",
                    "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\nr,R,1,,,gold:1\n");
            env.writeCsv("upgrades.csv",
                    "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,"
                            + "required_items,effects\nn,c,N,5:1.2,,d,0,,unlock:r\n");
            env.writeCsv("kits.csv",
                    "kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values\n"
                            + "k,K,d,*,0,,\n");
            env.writeCsv("biomes.csv", "biome_ids,display_name,effects\n*,Anywhere,\n");
            env.writeCsv("needs.csv", "need_id,display_name,min_pop,cycle_minutes,tiers,unmet,unmet_happiness\n");
            env.loadBundledRegistries();

            List<String> lines = ConfigValidator.validate().lines();

            assertEquals(4, lines.size(), lines.toString());
            assertTrue(lines.get(0).startsWith("items.csv: header does not match"), lines.get(0));
            assertTrue(lines.get(1).startsWith("upgrades.csv line 2: n: repeat '5:1.2'"), lines.get(1));
            assertTrue(lines.get(2).startsWith("productions.csv [r]: output 'gold'"), lines.get(2));
            assertTrue(lines.get(3).startsWith("kits.csv [k]: weight 0"), lines.get(3));
        }
    }
}
