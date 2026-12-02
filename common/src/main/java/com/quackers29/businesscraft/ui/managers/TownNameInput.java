package com.quackers29.businesscraft.ui.managers;

import java.util.Optional;

/** What the rename popup sends. Length and character rules stay with the server. */
final class TownNameInput {
    private TownNameInput() {
    }

    /** The trimmed name, or empty when nothing but whitespace was typed. */
    static Optional<String> normalize(String typed) {
        if (typed == null || typed.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(typed.strip());
    }
}
