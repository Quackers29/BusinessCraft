package com.quackers29.businesscraft.ui.modal.core;

import java.util.OptionalInt;

/** Parses the text of a numeric popup field. */
final class NumericInput {
    private NumericInput() {
    }

    /** Blank input is 0. Empty result means the text is not a number that fits an int. */
    static OptionalInt parse(String text) {
        if (text == null || text.isEmpty()) {
            return OptionalInt.of(0);
        }
        try {
            return OptionalInt.of(Integer.parseInt(text));
        } catch (NumberFormatException e) {
            return OptionalInt.empty();
        }
    }
}
