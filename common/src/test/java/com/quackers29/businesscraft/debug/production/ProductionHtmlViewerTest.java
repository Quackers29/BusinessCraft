package com.quackers29.businesscraft.debug.production;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The HTML viewer is written beside every report, works offline and is built only from what the log holds. */
class ProductionHtmlViewerTest {
    private static final Pattern DATA = Pattern.compile(
            "<script id=\"" + ProductionHtmlViewer.DATA_ELEMENT_ID + "\" type=\"application/json\">(.*?)</script>",
            Pattern.DOTALL);

    @TempDir
    Path temp;
    private final List<String> rows = new ArrayList<>();

    @Test
    void everyReportWritesASelfContainedViewer() throws Exception {
        customRun(true);
        ProductionReport.Result result = write();
        assertNotNull(result.viewer());
        String html = Files.readString(result.viewer());
        assertTrue(html.startsWith("<!DOCTYPE html>"));
        assertFalse(html.contains("http://") || html.contains("https://"), "the page must not load anything");
        assertFalse(html.contains("{{") || html.contains("/*{{"), "every placeholder is filled");
        for (String module : ProductionHtmlViewer.MODULES) {
            assertTrue(html.contains("// ---- " + module), module + " is inlined");
        }
        assertTrue(Files.readString(result.report()).contains(result.viewer().getFileName().toString()),
                "the report links the viewer");
    }

    @Test
    void theDataIsDiscoveredFromTheLog() throws Exception {
        customRun(true);
        JsonObject data = data(write());
        JsonArray towns = data.getAsJsonArray("towns");
        assertEquals(2, towns.size());
        assertEquals("Zeta Hold", towns.get(0).getAsJsonObject().get("name").getAsString());
        assertEquals("test:crystal_caves", towns.get(0).getAsJsonObject().get("biome").getAsString());
        assertEquals("Odd Kit", towns.get(0).getAsJsonObject().get("kit").getAsString());
        List<String> resources = new ArrayList<>();
        data.getAsJsonArray("resources").forEach(r -> resources.add(r.getAsJsonObject().get("id").getAsString()));
        assertEquals(List.of("money", "unobtainium"), resources, "stats in the stock column are not resources");

        JsonObject zeta = data.getAsJsonArray("series").get(0).getAsJsonObject();
        assertEquals(List.of(5.0, 7.0, 9.0), decode(zeta.getAsJsonObject("stock:unobtainium"), 3));
        assertEquals(List.of(1.25, 1.5, 1.75), decode(zeta.getAsJsonObject("price:unobtainium"), 3));
        assertEquals(List.of(50.0, 50.0, 50.0), decode(zeta.getAsJsonObject("cap:unobtainium"), 3));
        assertEquals(50.0, zeta.getAsJsonObject("cap:unobtainium").get("c").getAsDouble(), "flat series are one value");
        JsonObject global = data.getAsJsonObject("global").getAsJsonObject("series");
        assertEquals(List.of(2.0, 2.0, 3.0), decode(global.getAsJsonObject("price:unobtainium"), 3));

        // The second town only reported from the second round: its first round is empty.
        JsonObject late = data.getAsJsonArray("series").get(1).getAsJsonObject();
        List<Double> pop = decode(late.getAsJsonObject("stat:pop"), 3);
        assertEquals(null, pop.get(0));
        assertEquals(8.0, pop.get(2));

        JsonObject unobtainium = data.getAsJsonObject("auctions").getAsJsonObject("unobtainium");
        assertEquals(List.of(0.0, 1.0, 0.0), decode(unobtainium.getAsJsonObject("listed"), 3));
        assertEquals(List.of(0.0, 0.0, 1.0), decode(unobtainium.getAsJsonObject("won"), 3));

        List<String> kinds = new ArrayList<>();
        data.getAsJsonArray("markers").forEach(m -> kinds.add(m.getAsJsonObject().get("kind").getAsString()));
        assertTrue(kinds.contains("research") && kinds.contains("reload"), kinds.toString());
    }

    @Test
    void theAxisIsInProductionHoursAtTheRunsTimeScale() throws Exception {
        customRun(true);
        JsonObject data = data(write());
        JsonObject meta = data.getAsJsonObject("meta");
        assertEquals(20.0, meta.get("timeScale").getAsDouble());
        assertEquals(3600.0, meta.get("ticksPerHour").getAsDouble(), "72,000 / time scale");
        JsonArray hours = data.getAsJsonArray("hours");
        assertEquals(0.0, hours.get(0).getAsDouble());
        assertEquals(1.0, hours.get(1).getAsDouble());
        assertEquals(2.0, hours.get(2).getAsDouble());
    }

    @Test
    void anOldLogWithoutTownPricesStillGivesAViewer() throws Exception {
        customRun(false);
        JsonObject data = data(write());
        JsonObject zeta = data.getAsJsonArray("series").get(0).getAsJsonObject();
        assertFalse(zeta.has("price:unobtainium"));
        assertTrue(zeta.has("stock:unobtainium"));
    }

    @Test
    void aViewerCanBeWrittenForAnExistingLog() throws Exception {
        customRun(true);
        Path events = events();
        Path html = ProductionHtmlViewer.writeFor(events);
        assertEquals("production-viewer-x.html", html.getFileName().toString());
        assertTrue(Files.readString(html).contains("Zeta Hold"));
    }

    @Test
    void everyModuleFileIsInlined() throws Exception {
        Path dir = Path.of("src", "showcase", "resources", "production-viewer");
        try (var files = Files.walk(dir)) {
            List<String> scripts = files.filter(f -> f.toString().endsWith(".js"))
                    .map(f -> dir.relativize(f).toString().replace('\\', '/')).sorted().toList();
            assertEquals(scripts, ProductionHtmlViewer.MODULES.stream().sorted().toList());
        }
    }

    @Test
    void numbersKeepFourSignificantDigits() {
        assertEquals("12345", ProductionViewerData.number(12345));
        assertEquals("1235", ProductionViewerData.number(1234.56));
        assertEquals("0.1235", ProductionViewerData.number(0.123456));
        assertEquals("-2.5", ProductionViewerData.number(-2.5));
        assertEquals("0.00012", ProductionViewerData.number(0.00012));
        assertEquals("null", ProductionViewerData.number(Double.NaN));
    }

    @Test
    void textCannotCloseTheEmbeddingScript() throws Exception {
        rows.add(row(0, "", "", ProductionEvent.RUN_INFO, "run", "profile=</script><b>x", ""));
        snapshot(0, "T", "t", "money=1", "money:10", "");
        String html = Files.readString(write().viewer());
        Matcher matcher = DATA.matcher(html);
        assertTrue(matcher.find());
        assertFalse(matcher.group(1).contains("</"));
    }

    // ---- a run with made-up towns, biomes, kits and items: nothing in the viewer may expect real ones

    private void customRun(boolean withPrices) {
        rows.add(row(0, "", "", ProductionEvent.RUN_INFO, "run",
                "profile=custom;time_scale=20;seed=7;reload_at_hours=1.5", ""));
        for (int round = 0; round < 3; round++) {
            long tick = round * 3600L;
            String prices = withPrices ? ";prices=unobtainium:" + (1.25 + 0.25 * round) + ",money:1" : "";
            rows.add(row(tick, "Zeta Hold", "z", ProductionEvent.STATE_SNAPSHOT, "z",
                    "biome=test:crystal_caves;kit=Odd Kit;caps=unobtainium:50,money:1000;buy_at=unobtainium:10;"
                            + "sell_at=unobtainium:40;escrow=;happiness=70;pop=" + (10 + round) + ";pop_cap=20;wu=3;"
                            + "wu_cap=9;border=12" + prices,
                    "border=12;money=100;pop=" + (10 + round) + ";unobtainium=" + (5 + 2 * round) + ";wu=3"));
            if (round > 0) {
                rows.add(row(tick, "Alpha Rest", "a", ProductionEvent.STATE_SNAPSHOT, "a",
                        "biome=test:void;kit=Other;caps=unobtainium:50,money:1000;happiness=60;pop=" + (6 + round)
                                + ";pop_cap=20;wu=1;wu_cap=9" + prices,
                        "money=50;pop=" + (6 + round)));
            }
            rows.add(row(tick, "", "", ProductionEvent.MARKET_SNAPSHOT, "market",
                    round == 2 ? "money=1;unobtainium=3" : "money=1;unobtainium=2", ""));
        }
        rows.add(row(1800, "Zeta Hold", "z", ProductionEvent.RESEARCH_STARTED, "deep_drill", "cost=money:0;level=1", ""));
        rows.add(row(3000, "Zeta Hold", "z", ProductionEvent.CONTRACT_LISTED, "c1",
                "price_per_unit=2;price_total=4;quantity=2;resource=unobtainium", ""));
        rows.add(row(5000, "Alpha Rest", "a", ProductionEvent.CONTRACT_WON, "c1",
                "counterpart=Zeta Hold;counterpart_id=z;price_per_unit=2;price_total=4;quantity=2;resource=unobtainium", ""));
    }

    private void snapshot(long tick, String town, String id, String stock, String caps, String escrow) {
        rows.add(row(tick, town, id, ProductionEvent.STATE_SNAPSHOT, id,
                "caps=" + caps + ";escrow=" + escrow + ";happiness=50;pop=5;pop_cap=10;wu=1;wu_cap=10", stock));
    }

    private static String row(long tick, String town, String id, String type, String subject, String details,
            String stock) {
        return Csv.row("2026-01-01T00:00:00.000Z", Long.toString(tick), town, id, type, subject, "", details, stock);
    }

    private Path events() throws Exception {
        Path events = temp.resolve("production-events-x.csv");
        List<String> lines = new ArrayList<>();
        lines.add(Csv.row(ProductionEventLog.COLUMNS.toArray(String[]::new)));
        lines.addAll(rows);
        Files.write(events, lines);
        return events;
    }

    private ProductionReport.Result write() throws Exception {
        return ProductionReport.write(events(), temp.resolve("production-report-x.md"), List.of(), 0, 0);
    }

    private static JsonObject data(ProductionReport.Result result) throws Exception {
        Matcher matcher = DATA.matcher(Files.readString(result.viewer()));
        assertTrue(matcher.find(), "the page embeds its data");
        return JsonParser.parseString(matcher.group(1)).getAsJsonObject();
    }

    /** The same decoding as the viewer's data.js. */
    static List<Double> decode(JsonObject encoded, int length) {
        List<Double> out = new ArrayList<>();
        if (encoded.has("c")) {
            for (int i = 0; i < length; i++) {
                out.add(encoded.get("c").isJsonNull() ? null : encoded.get("c").getAsDouble());
            }
        } else if (encoded.has("r")) {
            JsonArray runs = encoded.getAsJsonArray("r");
            for (int r = 0; r < runs.size(); r += 2) {
                for (int n = 0; n < runs.get(r + 1).getAsInt(); n++) {
                    out.add(runs.get(r).isJsonNull() ? null : runs.get(r).getAsDouble());
                }
            }
        } else {
            encoded.getAsJsonArray("v").forEach(v -> out.add(v.isJsonNull() ? null : v.getAsDouble()));
        }
        return out;
    }
}
