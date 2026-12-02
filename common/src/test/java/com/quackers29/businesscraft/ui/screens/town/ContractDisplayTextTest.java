package com.quackers29.businesscraft.ui.screens.town;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContractDisplayTextTest {
    @Test
    void emptyTypeDoesNotThrow() {
        assertEquals("", ContractDisplayText.capitalise(""));
        assertEquals("", ContractDisplayText.capitalise(null));
        assertEquals("Sell", ContractDisplayText.capitalise("sell"));
    }

    @Test
    void malformedProgressIsNotComplete() {
        for (String bad : new String[] { null, "", "/", "5/", "5", "1/2/3" }) {
            assertFalse(ContractDisplayText.isProgressComplete(bad), String.valueOf(bad));
        }
        assertTrue(ContractDisplayText.isProgressComplete("5 / 5"));
        assertFalse(ContractDisplayText.isProgressComplete("4/5"));
    }
}
