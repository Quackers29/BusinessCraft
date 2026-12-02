package com.quackers29.businesscraft.town.components;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PassMemoTest {

    @Test
    void countsOncePerKeyUntilCleared() {
        AtomicInteger scans = new AtomicInteger();
        PassMemo<String> memo = new PassMemo<>(key -> scans.incrementAndGet());

        assertEquals(1, memo.get("wood"));
        assertEquals(1, memo.get("wood"));
        assertEquals(2, memo.get("iron"));
        memo.clear();
        assertEquals(3, memo.get("wood"));
        assertEquals(3, scans.get());
    }
}
