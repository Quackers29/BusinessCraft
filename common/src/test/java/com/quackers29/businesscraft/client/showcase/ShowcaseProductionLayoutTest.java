package com.quackers29.businesscraft.client.showcase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ShowcaseProductionLayoutTest {

    @Test
    void twelveUniquelyNamedTownsOnAFourByThreeGrid() {
        assertEquals(12, ShowcaseProductionLayout.TOWNS.size());
        Set<String> names = new HashSet<>();
        Set<String> cells = new HashSet<>();
        for (ShowcaseProductionLayout.TownSpec town : ShowcaseProductionLayout.TOWNS) {
            assertTrue(names.add(town.name()), "duplicate name " + town.name());
            assertTrue(cells.add(town.column() + "," + town.row()), "two towns on one cell");
            assertTrue(town.column() >= 0 && town.column() < 4 && town.row() >= 0 && town.row() < 3, town.name());
        }
    }

    /** Every land of the bundled biomes.csv has a town: plains, forest, mountains and dry lands. */
    @Test
    void everyLandHasATown() {
        Set<String> biomes = new HashSet<>();
        for (ShowcaseProductionLayout.TownSpec town : ShowcaseProductionLayout.TOWNS) {
            biomes.add(town.biome());
        }
        assertTrue(biomes.contains("minecraft:plains"));
        assertTrue(biomes.contains("minecraft:forest"));
        assertTrue(biomes.stream().anyMatch(b -> b.endsWith("_peaks")), "a mountain town");
        assertTrue(biomes.contains("minecraft:desert"));
    }

    /** Placement needs the two border radii between centres; the gap leaves room to grow before blocking. */
    @Test
    void townsCanBePlacedAndStillHaveRoomToGrow() {
        int min = ShowcaseProductionLayout.minDistance(ShowcaseProductionLayout.SPACING);
        assertEquals(ShowcaseProductionLayout.SPACING, min);
        assertTrue(min >= 2 * ShowcaseProductionLayout.BORDER_RADIUS, "placement would be refused");
        assertTrue(min > 2 * ShowcaseProductionLayout.BORDER_RADIUS, "borders could never grow");
        assertEquals(10 * 26, ShowcaseProductionLayout.minDistance(10 * 26));
    }

    /** Every active kit in the bundled kits.csv is used, and every kit named here exists. */
    @Test
    void everyBundledKitIsUsed() throws Exception {
        Set<String> bundled = new LinkedHashSet<>();
        for (String line : bundledResource("/assets/businesscraft/config/kits.csv").split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("kit_id")) {
                continue;
            }
            bundled.add(columns(trimmed).get(1));
        }
        Set<String> used = new LinkedHashSet<>();
        for (ShowcaseProductionLayout.TownSpec town : ShowcaseProductionLayout.TOWNS) {
            assertTrue(bundled.contains(town.kit()), town.name() + " uses unknown kit " + town.kit());
            used.add(town.kit());
        }
        assertEquals(bundled, used, "every active bundled kit is used");
    }

    @Test
    void signsFitAndStayInsideTheirOwnBorder() {
        for (ShowcaseProductionLayout.TownSpec town : ShowcaseProductionLayout.TOWNS) {
            List<String> sign = town.sign();
            assertTrue(sign.size() <= 4, town.name());
            sign.forEach(line -> assertTrue(line.length() <= ShowcaseProductionLayout.SIGN_LINE_MAX, line));
            assertEquals(town.name().toUpperCase(java.util.Locale.ROOT), sign.get(0));
        }
        double offset = Math.sqrt((double) ShowcaseProductionLayout.SIGN_DX * ShowcaseProductionLayout.SIGN_DX
                + (double) ShowcaseProductionLayout.SIGN_DZ * ShowcaseProductionLayout.SIGN_DZ);
        assertTrue(offset < ShowcaseProductionLayout.BORDER_RADIUS);
    }

    @Test
    void wrapKeepsWordsWhole() {
        assertEquals(List.of("Rare Exotic", "Haven"), ShowcaseProductionLayout.wrap("Rare Exotic Haven", 15, 2));
        assertEquals(List.of("Farming Village"), ShowcaseProductionLayout.wrap("Farming Village", 15, 2));
    }

    /** The layout plans around the bundled border, and the production world needs these switched on. */
    @Test
    void bundledConfigMatchesTheLayout() throws Exception {
        String bundled = bundledResource("/assets/businesscraft/config/businesscraft.toml");
        assertEquals("true", sectionValue(bundled, "production", "enabled"));
        assertEquals("true", sectionValue(bundled, "research", "enabled"));
        assertEquals("true", sectionValue(bundled, "contracts", "enabled"));
        assertEquals(Integer.toString(ShowcaseProductionLayout.BORDER_RADIUS),
                sectionValue(bundled, "general", "defaultBorderRadius"));
    }

    /** The time scale is applied in Java; the script must not also raise the pace dials. */
    @Test
    void productionRunScriptLeavesThePaceToTheTimeScale() throws Exception {
        String script = Files.readString(Path.of("..", "tools", "showcase-play.sh"));
        assertFalse(script.contains("speedMultiplier[ \\t]*="), "tools/showcase-play.sh still rewrites speedMultiplier");
    }

    private static List<String> columns(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (char c : line.toCharArray()) {
            if (c == '"') {
                quoted = !quoted;
            } else if (c == ',' && !quoted) {
                out.add(cell.toString());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        out.add(cell.toString());
        return out;
    }

    private static String bundledResource(String path) throws Exception {
        try (InputStream in = ShowcaseProductionLayoutTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path + " is missing from the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String sectionValue(String toml, String section, String key) {
        String current = "";
        for (String line : toml.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("[") && trimmed.endsWith("]") && !trimmed.startsWith("[[")) {
                current = trimmed.substring(1, trimmed.length() - 1);
            }
            if (current.equals(section) && (trimmed.startsWith(key + " ") || trimmed.startsWith(key + "="))) {
                int eq = trimmed.indexOf('=');
                if (eq > 0) {
                    return trimmed.substring(eq + 1).trim();
                }
            }
        }
        return "";
    }
}
