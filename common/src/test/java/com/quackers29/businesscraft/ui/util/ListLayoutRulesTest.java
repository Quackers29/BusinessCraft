package com.quackers29.businesscraft.ui.util;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ListLayoutRulesTest {

    @Test
    void truncateHonoursTheCharacterLimit() {
        assertEquals("", UiRules.truncate(null, 5));
        assertEquals("Oak", UiRules.truncate("Oak", 3));
        assertEquals("Oa…", UiRules.truncate("Oakville", 3));
        assertEquals(15, UiRules.truncate("A very long bidder town name", 15).length());
    }

    @Test
    void resourceQuantitiesKeepTheirOrder() {
        Map<String, Long> source = new LinkedHashMap<>();
        for (String name : List.of("work", "zinc", "apple", "wood", "bread", "iron")) {
            source.put(name, 3L);
        }
        assertEquals(List.copyOf(source.keySet()), List.copyOf(UiRules.toIntQuantities(source).keySet()));
    }

    @Test
    void scrolledOffRowsAreOutsideTheViewport() {
        assertFalse(UiRules.inViewport(9, 10, 50));
        assertTrue(UiRules.inViewport(10, 10, 50));
        assertTrue(UiRules.inViewport(59, 10, 50));
        assertFalse(UiRules.inViewport(60, 10, 50));
    }

    @Test
    void contractPagesReachEveryContract() {
        assertEquals(1, Pagination.pageCount(0, 20));
        assertEquals(1, Pagination.pageCount(20, 20));
        assertEquals(2, Pagination.pageCount(21, 20));
        assertEquals(0, Pagination.clampPage(-1, 45, 20));
        assertEquals(2, Pagination.clampPage(2, 45, 20));
        assertEquals(1, Pagination.clampPage(2, 40, 20));
        assertEquals(0, Pagination.clampPage(3, 0, 20));
    }
}
