package com.quackers29.businesscraft.event;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

class TickIntervalsTest {

    @Test
    void dueOnlyOnMultiplesOfTheInterval() {
        assertTrue(TickIntervals.isDue(0, 10));
        assertFalse(TickIntervals.isDue(1, 10));
        assertFalse(TickIntervals.isDue(9, 10));
        assertTrue(TickIntervals.isDue(10, 10));
        assertFalse(TickIntervals.isDue(11, 10));
        assertTrue(TickIntervals.isDue(200, 10));
    }

    @Test
    void everyPlayerRunsOncePerIntervalRegardlessOfOtherPlayers() {
        int[] ages = {0, 3};
        int[] runs = new int[ages.length];
        for (int serverTick = 0; serverTick < 100; serverTick++) {
            for (int player = 0; player < ages.length; player++) {
                if (TickIntervals.isDue(ages[player] + serverTick, 10)) {
                    runs[player]++;
                }
            }
        }
        assertArrayEquals(new int[] {10, 10}, runs);
    }

    @Test
    void boundaryTrackerKeepsNoSharedMutableCounter() {
        for (Field field : PlayerBoundaryTracker.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType().isPrimitive()) {
                assertTrue(Modifier.isFinal(field.getModifiers()), "mutable static counter: " + field.getName());
            }
        }
    }
}
