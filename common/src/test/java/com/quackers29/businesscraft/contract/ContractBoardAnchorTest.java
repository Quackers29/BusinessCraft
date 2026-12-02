package com.quackers29.businesscraft.contract;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContractBoardAnchorTest {

    @Test
    void resolveAnchor_alwaysReturnsOverworldForAnyDimension() {
        Object overworld = new Object();
        Object nether = new Object();
        Object end = new Object();

        assertSame(overworld, ContractBoardAnchor.resolveAnchor(overworld, overworld));
        assertSame(overworld, ContractBoardAnchor.resolveAnchor(nether, overworld));
        assertSame(overworld, ContractBoardAnchor.resolveAnchor(end, overworld));
    }

    @Test
    void resolveAnchor_fallsBackToLevelWhenOverworldUnavailable() {
        Object level = new Object();
        assertSame(level, ContractBoardAnchor.resolveAnchor(level, null));
        assertNull(ContractBoardAnchor.resolveAnchor(null, level));
        assertNull(ContractBoardAnchor.resolveAnchor(null, null));
    }

    @Test
    void isAnchor_trueOnlyForOverworldInstance() {
        Object overworld = new Object();
        Object nether = new Object();

        assertTrue(ContractBoardAnchor.isAnchor(overworld, overworld));
        assertFalse(ContractBoardAnchor.isAnchor(nether, overworld));
        assertFalse(ContractBoardAnchor.isAnchor(overworld, null));
        assertFalse(ContractBoardAnchor.isAnchor(null, overworld));
    }

    @Test
    void nullServerLevelHelpers_handleNullSafely() {
        assertNull(ContractBoardAnchor.resolveAnchorLevel(null));
        assertFalse(ContractBoardAnchor.isAnchorLevel(null));
    }
}
