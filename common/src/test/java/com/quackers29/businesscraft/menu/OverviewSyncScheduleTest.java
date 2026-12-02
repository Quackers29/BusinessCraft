package com.quackers29.businesscraft.menu;

import com.quackers29.businesscraft.config.ConfigLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverviewSyncScheduleTest {
    @Test
    void sendsImmediatelyOnceThenOncePerSecond() {
        OverviewSyncSchedule schedule = new OverviewSyncSchedule();
        int sent = 0;
        for (long tick = 1000; tick < 1100; tick++) {
            if (schedule.takeDue(true, tick)) {
                sent++;
            }
        }
        assertEquals(5, sent);
    }

    @Test
    void aMissingTownIsNeverSent_andTheImmediateSyncSurvivesUntilItExists() {
        OverviewSyncSchedule schedule = new OverviewSyncSchedule();
        assertFalse(schedule.takeDue(false, 5));
        assertTrue(schedule.takeDue(true, 6));
        assertFalse(schedule.takeDue(false, 100));
    }

    @Test
    void theRefreshPeriodComesFromConfig() {
        int saved = ConfigLoader.overviewRefreshTicks;
        try {
            assertEquals(20, saved);
            ConfigLoader.overviewRefreshTicks = 50;
            OverviewSyncSchedule schedule = new OverviewSyncSchedule();
            int sent = 0;
            for (long tick = 1000; tick < 1100; tick++) {
                if (schedule.takeDue(true, tick)) {
                    sent++;
                }
            }
            assertEquals(2, sent);
        } finally {
            ConfigLoader.overviewRefreshTicks = saved;
        }
    }
}
