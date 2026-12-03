package com.quackers29.businesscraft.entity;

import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.entity.TouristTradeCatalog.TradeDef;
import com.quackers29.businesscraft.entity.tourist.TouristLook;
import com.quackers29.businesscraft.entity.tourist.TouristLooks;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** {@code tourist_trades.csv}: bundled defaults, look overrides, validation and the synced rows. */
class TouristTradeCsvTest {

    private static final String HEADER = "list,deal_id,cost_item,cost_count,result_item,result_count,min_level\n";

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
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private void load(String rows) throws IOException {
        env.writeCsv(TouristTradeCatalog.CONFIG_FILE_NAME, HEADER + rows);
        ValidationReport.reset();
        TouristTradeCatalog.load();
    }

    private static List<String> ids(String lookId) {
        return TouristTradeCatalog.forLook(lookId).stream().map(TradeDef::id).toList();
    }

    private static String report() {
        return String.join("\n", ValidationReport.current().lines());
    }

    /** {@code count} distinct valid rows. */
    private static String rows(String list, int count) {
        StringBuilder out = new StringBuilder();
        for (int i = 1; i <= count; i++) {
            out.append(list).append(",deal").append(i).append(",bread,").append(i).append(",torch,1,1\n");
        }
        return out.toString();
    }

    @Test
    void bundledFile_loadsCleanAndNamesEveryTypeAndLook() throws IOException {
        TouristTradeCatalog.load();

        assertTrue(ValidationReport.current().isClean(), report());
        assertEquals(104, TouristTradeCatalog.all().size());
        String bundled;
        try (InputStream in = getClass().getResourceAsStream("/assets/businesscraft/config/tourist_trades.csv")) {
            bundled = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (TouristType type : TouristType.values()) {
            assertTrue(bundled.contains("\ntype:" + type.name().toLowerCase() + ","), type + " has rows");
        }
        for (TouristLook look : TouristLooks.all()) {
            assertTrue(bundled.matches("(?s).*[ :]" + look.id() + "[*, \n].*"), look.id() + " is named");
            assertTrue(TouristTradeCatalog.forLook(look.id()).size() > 1, look.id() + " has deals");
        }
        for (String look : List.of("desert_guide", "safari_sightseer", "coast_visitor", "festival_guest",
                "night_luxury", "bazaar_merchant", "harbour_skipper", "canyon_scout", "alpine_walker",
                "station_conductor")) {
            assertTrue(bundled.contains("\nlook:" + look + ","), look + " keeps its own deals");
        }
    }

    @Test
    void titlesAreBuiltFromTheRow() {
        TouristTradeCatalog.load();

        assertEquals("Travel Ticket", TouristTradeCatalog.forLook("desert_guide").get(0).title());
        assertEquals("4 cactus for 8 sand", TouristTradeCatalog.findDef("desert_guide", "desert_cactus").title());
        assertEquals("4 daisies for 6 wheat", TouristTradeCatalog.findDef("spa_guest", "pilgrim_flowers").title());
        assertEquals("Journal for 6 bread", TouristTradeCatalog.findDef("spa_guest", "pilgrim_journal").title());
        assertEquals("8 torches for 4 bread", TouristTradeCatalog.findDef("trail_hiker", "trail_torches").title());
    }

    @Test
    void lookRowsReplaceTheTypeRows_andTheTicketStaysFirst() throws IOException {
        load("type:pilgrim,p1,bread,6,candle,2,1\n"
                + "look:desert_guide,d1,minecraft:sand,8,minecraft:cactus,4,2\n");

        assertTrue(ValidationReport.current().isClean(), report());
        assertEquals(List.of("ticket", "d1"), ids("desert_guide"));
        assertEquals(List.of("ticket", "p1"), ids("garden_pilgrim"));
        assertEquals(List.of("ticket"), ids("market_shopper"));
        TradeDef deal = TouristTradeCatalog.forLook("desert_guide").get(1);
        assertEquals(Items.SAND, deal.costItem());
        assertEquals(4, deal.resultCount());
        assertEquals(2, deal.minLevel());
    }

    @Test
    void commentedOutRowsAreIgnoredQuietly() throws IOException {
        load("#type:pilgrim,p1,bread,6,candle,2,1\n#look:desert_guide,d1,sand,8,cactus,4,1\n");

        assertTrue(ValidationReport.current().isClean(), report());
        assertEquals(List.of("ticket"), ids("garden_pilgrim"));
    }

    @Test
    void unknownItemsSkipOnlyTheirRow() throws IOException {
        load("type:pilgrim,bad,mod:nothing,6,candle,2,1\n"
                + "type:pilgrim,air,bread,6,minecraft:air,1,1\n"
                + "type:pilgrim,good,bread,6,candle,2,1\n"
                + "look:desert_guide,bad2,bread,6,breadd,1,1\n");

        assertEquals(3, ValidationReport.current().errors().size(), report());
        assertTrue(report().contains("tourist_trades.csv line 2: cost_item 'mod:nothing' is an unknown item"), report());
        assertEquals(List.of("ticket", "good"), ids("garden_pilgrim"));
        assertEquals(List.of("ticket", "good"), ids("desert_guide"), "a look with no usable row keeps its type's deals");
    }

    @Test
    void badCountsAndLevelsAreRejected() throws IOException {
        load("type:pilgrim,a,bread,0,candle,1,1\n"
                + "type:pilgrim,b,bread,65,candle,1,1\n"
                + "type:pilgrim,c,bread,6,spyglass,2,1\n"
                + "type:pilgrim,d,bread,6,candle,x,1\n"
                + "type:pilgrim,e,bread,6,candle,1,0\n"
                + "type:pilgrim,f,bread,6,candle,1,6\n"
                + "type:pilgrim,g,bread,64,candle,64,5\n");

        assertEquals(6, ValidationReport.current().errors().size(), report());
        assertEquals(List.of("ticket", "g"), ids("garden_pilgrim"));
    }

    @Test
    void clashingRowsAreRejected() throws IOException {
        load("type:pilgrim,a,bread,6,candle,1,1\n"
                + "type:pilgrim,a,bread,7,candle,1,1\n"
                + "type:pilgrim,b,bread,6,candle,1,2\n"
                + "type:pilgrim,ticket,bread,8,candle,1,1\n"
                + "type:pilgrim,copy,paper,1,paper,1,1\n");

        assertEquals(4, ValidationReport.current().errors().size(), report());
        assertEquals(List.of("ticket", "a"), ids("garden_pilgrim"));
    }

    @Test
    void unknownListNamesAreReported() throws IOException {
        load("type:wizard,a,bread,6,candle,1,1\n"
                + "pilgrim,b,bread,6,candle,1,1\n"
                + "look:nobody,c,bread,6,candle,1,1\n");

        assertTrue(report().contains("unknown list 'type:wizard'"), report());
        assertTrue(report().contains("unknown list 'pilgrim'"), report());
        assertTrue(report().contains("tourist_trades.csv [look:nobody]: unknown look id"), report());
        assertEquals(List.of("ticket"), ids("garden_pilgrim"));
    }

    @Test
    void thirtyOneResolvedRowsFit() throws IOException {
        load(rows("look:desert_guide", 30));

        assertTrue(ValidationReport.current().isClean(), report());
        assertEquals(31, TouristTradeCatalog.forLook("desert_guide").size());
    }

    @Test
    void anOversizedListIsIgnoredWithAFallback() throws IOException {
        load("type:pilgrim,p1,bread,6,candle,1,1\n" + rows("look:desert_guide", 31) + rows("type:shopper", 31));

        assertEquals(2, ValidationReport.current().errors().size(), report());
        assertTrue(report().contains("resolves to 32 rows"), report());
        assertEquals(List.of("ticket", "p1"), ids("desert_guide"), "the look falls back to its type");
        assertEquals(List.of("ticket"), ids("market_shopper"), "the type falls back to the ticket");
    }

    @Test
    void reloadPicksUpEdits_andAnOldHeaderLoadsNothing() throws IOException {
        load("type:pilgrim,a,bread,6,candle,1,1\n");
        load("type:pilgrim,b,bread,6,candle,1,1\n");
        assertEquals(List.of("ticket", "b"), ids("garden_pilgrim"));

        env.writeCsv(TouristTradeCatalog.CONFIG_FILE_NAME, "list,deal_id\ntype:pilgrim,c\n");
        ValidationReport.reset();
        TouristTradeCatalog.load();

        assertEquals(1, ValidationReport.current().errors().size(), report());
        assertEquals(List.of("ticket"), ids("garden_pilgrim"));
    }
}
