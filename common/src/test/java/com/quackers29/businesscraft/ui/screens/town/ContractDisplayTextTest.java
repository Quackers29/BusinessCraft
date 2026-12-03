package com.quackers29.businesscraft.ui.screens.town;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ContractDisplayTextTest {
    @Test
    void emptyTypeDoesNotThrow() {
        assertEquals("", ContractDisplayText.capitalise(""));
        assertEquals("", ContractDisplayText.capitalise(null));
        assertEquals("Sell", ContractDisplayText.capitalise("sell"));
    }
}
