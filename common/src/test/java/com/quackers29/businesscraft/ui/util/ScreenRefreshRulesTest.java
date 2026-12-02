package com.quackers29.businesscraft.ui.util;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ScreenRefreshRulesTest {

    @Test
    void paymentBoardScrollsOnlyPastTheVisibleRows() {
        assertFalse(UiRules.needsScroll(0, 3));
        assertFalse(UiRules.needsScroll(3, 3));
        assertTrue(UiRules.needsScroll(4, 3));
    }

    @Test
    void platformListCountsTheHeaderRow() {
        assertEquals(0, UiRules.platformListRows(0));
        assertEquals(2, UiRules.platformListRows(1));
        assertEquals(11, UiRules.platformListRows(10));
    }

    @Test
    void preloadedMapTownsSurviveInit() {
        Map<String, Integer> preloaded = Map.of("town", 1);
        assertSame(preloaded, UiRules.retainOrEmpty(preloaded));
        assertTrue(UiRules.retainOrEmpty(null).isEmpty());
    }

    @Test
    void screenReleasesOnceAndRebuildsWhenShownAgain() {
        ScreenLifecycleGuard guard = new ScreenLifecycleGuard();
        AtomicInteger released = new AtomicInteger();
        AtomicInteger rebuilt = new AtomicInteger();

        guard.init(rebuilt::incrementAndGet);
        assertEquals(0, rebuilt.get(), "first init and resize keep the constructed managers");

        guard.removed(released::incrementAndGet);
        guard.removed(released::incrementAndGet);
        assertEquals(1, released.get());

        guard.init(rebuilt::incrementAndGet);
        guard.init(rebuilt::incrementAndGet);
        assertEquals(1, rebuilt.get());

        guard.removed(released::incrementAndGet);
        assertEquals(2, released.get(), "leaving the rebuilt screen releases again");
    }

    @Test
    void renameIsReportedOnce() {
        ChangeWatcher<String> watcher = new ChangeWatcher<>();
        assertFalse(watcher.changed("Oakville"));
        assertFalse(watcher.changed("Oakville"));
        assertTrue(watcher.changed("Hillcrest"));
        assertFalse(watcher.changed("Hillcrest"));
    }
}
