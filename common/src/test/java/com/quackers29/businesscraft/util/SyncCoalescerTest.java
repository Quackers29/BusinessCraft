package com.quackers29.businesscraft.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class SyncCoalescerTest {

    @Test
    void aContinuousDrainSyncsOncePerIntervalAndKeepsTheLastChange() {
        SyncCoalescer sync = new SyncCoalescer();
        List<Long> synced = new ArrayList<>();
        for (long tick = 0; tick < 40; tick++) {
            if (tick < 25) {
                sync.markPending(); // one item leaves the slot every tick
            }
            if (sync.takeDue(tick, 10)) {
                synced.add(tick);
            }
        }
        assertEquals(List.of(0L, 10L, 20L, 30L), synced);
        assertFalse(sync.takeDue(100, 10), "nothing left to send");
    }
}
