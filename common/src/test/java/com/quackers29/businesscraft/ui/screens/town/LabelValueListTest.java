package com.quackers29.businesscraft.ui.screens.town;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LabelValueListTest {
    /** Every character is 6 px wide, like most of the Minecraft font. */
    private static final ToIntFunction<String> SIX_PX = text -> text.length() * 6;
    private static final int LINE = 9;

    @Test
    void shortValuesSitBesideTheirLabel() {
        LabelValueList.Layout layout = LabelValueList.layout(Map.of("Town:", "Brookside"), null, 216, 114,
                SIX_PX, LINE);
        LabelValueList.Row row = layout.rows().get(0);
        assertTrue(row.beside());
        assertEquals(List.of("Brookside"), row.lines());
        assertEquals(LINE + 4, row.height());
    }

    @Test
    void longValuesWrapUnderTheLabel() {
        String value = "two waiting for Riverside, one for Highmark, three for Stonecrag";
        LabelValueList.Layout layout = LabelValueList.layout(Map.of("Waiting:", value), null, 216, 114,
                SIX_PX, LINE);
        LabelValueList.Row row = layout.rows().get(0);
        assertFalse(row.beside());
        assertTrue(row.lines().size() > 1);
        assertEquals(LINE + 2 + row.lines().size() * (LINE + 1) + 3, row.height());
    }

    @Test
    void contentHeightAddsUpRowsAndKeepsOrderAndTooltips() {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("A:", "1");
        data.put("B:", "2");
        data.put("C:", "3");
        LabelValueList.Layout layout = LabelValueList.layout(data, Map.of("B:", "tip"), 216, 114, SIX_PX, LINE);
        assertEquals(List.of("A:", "B:", "C:"), layout.rows().stream().map(LabelValueList.Row::key).toList());
        assertEquals(3 * (LINE + 4), layout.contentHeight());
        assertNull(layout.rows().get(0).tooltip());
        assertEquals("tip", layout.rows().get(1).tooltip());
        assertEquals(0, layout.maxScroll());
    }

    @Test
    void scrollIsClampedToTheOverflow() {
        Map<String, String> data = new LinkedHashMap<>();
        for (int i = 0; i < 12; i++) {
            data.put("Row " + i + ":", "value");
        }
        LabelValueList.Layout layout = LabelValueList.layout(data, null, 216, 114, SIX_PX, LINE);
        assertEquals(102, layout.viewHeight());
        assertEquals(12 * (LINE + 4) - 102, layout.maxScroll());
        assertEquals(0, LabelValueList.clampScroll(-5, layout));
        assertEquals(layout.maxScroll(), LabelValueList.clampScroll(10_000, layout));
        assertEquals(20, LabelValueList.clampScroll(20, layout));
    }

    @Test
    void nothingToScrollBeforeTheFirstFrame() {
        assertFalse(new LabelValueList().mouseScrolled(-1));
    }
}
