package com.quackers29.businesscraft.town.viewmodel;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class ViewModelPushGateTest {

    @Test
    void nothingIsBuiltWithoutARecipient_andTheChangeStaysDue() {
        ViewModelPushGate gate = new ViewModelPushGate();
        assertFalse(gate.takeDue(false, 1, () -> false));
        assertTrue(gate.takeDue(false, 1, () -> true));
        assertFalse(gate.takeDue(false, 1, () -> fail("nothing new, no need to look for players")));

        assertFalse(gate.takeDue(true, 1, () -> false));
        assertTrue(gate.takeDue(false, 1, () -> true), "field change remembered");
        assertTrue(gate.takeDue(false, 2, () -> true));
    }
}
