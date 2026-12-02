package com.quackers29.businesscraft.platform;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlatformTouristCleanupSnapshotTest {
    @Test
    void actionMayRemoveFromTheCollectionBeingScanned() {
        List<Integer> live = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6));

        int count = PlatformTouristCleanup.forEachSnapshot(live, n -> n % 2 == 0, live::remove);

        assertEquals(3, count);
        assertEquals(List.of(1, 3, 5), live);
    }
}
