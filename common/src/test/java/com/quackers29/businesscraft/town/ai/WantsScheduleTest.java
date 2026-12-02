package com.quackers29.businesscraft.town.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WantsScheduleTest {

    @Test
    void runsOncePerIntervalAndAtOnceWhenResearchChanges() {
        WantsSchedule schedule = new WantsSchedule();
        assertTrue(schedule.takeDue(null, 3));
        assertFalse(schedule.takeDue(null, 3));
        assertFalse(schedule.takeDue(null, 3));
        assertTrue(schedule.takeDue(null, 3));

        assertTrue(schedule.takeDue("farm", 3), "research started");
        assertFalse(schedule.takeDue("farm", 3));
        assertTrue(schedule.takeDue(null, 3), "research finished");
    }
}
