package com.quackers29.businesscraft.testutil;

import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic, strength-two covering array for independent factors of different sizes.
 * Index values are deliberately opaque. The adapter decides what the choices mean.
 */
public final class Pairwise {
    private Pairwise() {}

    /** Every pair of choices on distinct axes occurs together. No claim of minimum size. */
    public static List<int[]> rows(int... sizes) {
        if (sizes.length == 0) throw new IllegalArgumentException("no factors");
        for (int size : sizes) if (size < 1) throw new IllegalArgumentException("empty factor");
        List<int[]> rows = new ArrayList<>();
        for (int i = 0; i < sizes[0]; ++i) {
            int[] row = new int[sizes.length];
            row[0] = i;
            rows.add(row);
        }
        // Grow one column at a time. For each new choice, remember uncovered earlier choices.
        for (int col = 1; col < sizes.length; ++col) {
            boolean[][][] covered = new boolean[sizes[col]][col][];
            for (var choice : covered) {
                for (int j = 0; j < col; ++j) choice[j] = new boolean[sizes[j]];
            }
            int rotation = col;
            for (int[] row : rows) {
                int best = -1, score = -1;
                for (int k = 0; k < sizes[col]; ++k) {
                    int option = (rotation + k) % sizes[col];
                    int gained = 0;
                    for (int j = 0; j < col; ++j) {
                        if (!covered[option][j][row[j]]) gained++;
                    }
                    if (gained > score) {
                        best = option;
                        score = gained;
                    }
                }
                row[col] = best;
                for (int j = 0; j < col; ++j) covered[best][j][row[j]] = true;
                rotation++;
            }
            for (int option = 0; option < sizes[col]; ++option) {
                while (true) {
                    int[] extra = new int[sizes.length];
                    extra[col] = option;
                    boolean needed = false;
                    for (int j = 0; j < col; ++j) {
                        extra[j] = (rows.size() + j) % sizes[j];
                        for (int k = 0; k < sizes[j]; ++k) {
                            if (!covered[option][j][k]) {
                                extra[j] = k;
                                covered[option][j][k] = true;
                                needed = true;
                                break;
                            }
                        }
                    }
                    if (!needed) break;
                    rows.add(extra);
                }
            }
        }
        return List.copyOf(rows);
    }
}
