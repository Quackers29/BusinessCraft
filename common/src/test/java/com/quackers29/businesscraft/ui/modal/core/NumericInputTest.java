package com.quackers29.businesscraft.ui.modal.core;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NumericInputTest {
    @Test
    void overflowAndGarbageAreRejectedInsteadOfThrowing() {
        assertEquals(OptionalInt.empty(), NumericInput.parse("99999999999"));
        assertEquals(OptionalInt.empty(), NumericInput.parse("-"));
        assertEquals(OptionalInt.of(0), NumericInput.parse(""));
        assertEquals(OptionalInt.of(Integer.MAX_VALUE), NumericInput.parse("2147483647"));
    }
}
