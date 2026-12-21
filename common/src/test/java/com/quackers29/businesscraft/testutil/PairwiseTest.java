package com.quackers29.businesscraft.testutil;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PairwiseTest {
    @Test void independentlyEnumeratedPairsArePresentInEveryShape() {
        for (int[] sizes : new int[][]{{2, 3}, {1, 4, 3, 1, 5}, {4, 2, 3, 3}, {3, 8, 2, 7, 1}}) {
            var rows = Pairwise.rows(sizes);
            assertEquals(rows.stream().map(Arrays::toString).toList(),
                    Pairwise.rows(sizes).stream().map(Arrays::toString).toList());
            for (int i = 0; i < sizes.length; i++) {
                for (int j = i + 1; j < sizes.length; j++) {
                    Set<Integer> seen = new HashSet<>();
                    for (int[] row : rows) {
                        assertTrue(row[i] >= 0 && row[i] < sizes[i] && row[j] >= 0 && row[j] < sizes[j]);
                        seen.add(row[i] * sizes[j] + row[j]);
                    }
                    assertEquals(sizes[i] * sizes[j], seen.size());
                }
            }
        }
    }

    @Test void emptyDomainsAreNotPassingCoverage() {
        assertThrows(IllegalArgumentException.class, Pairwise::rows);
        assertThrows(IllegalArgumentException.class, () -> Pairwise.rows(2, 0));
        assertEquals(3, Pairwise.rows(3).size());
    }

    @Test void aHundredFourWaySettingsRemainCheap() {
        int[] many = new int[100];
        Arrays.fill(many, 4);
        assertTrue(Pairwise.rows(many).size() < 250);
    }
}
