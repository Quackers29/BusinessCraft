package com.quackers29.businesscraft.contract;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The board only does closing work (on a copy of its list) when an open contract has expired. */
class IdleContractTickTest {

    private static SellContract contract(long durationMillis) {
        return new SellContract(UUID.randomUUID(), "Seller", durationMillis, "iron", 10, 1f);
    }

    @Test
    void onlyAnExpiredOpenContractNeedsClosing() {
        SellContract running = contract(60_000L);
        SellContract expired = contract(-60_000L);
        SellContract finished = contract(-60_000L);
        finished.complete();

        assertFalse(ContractBoard.hasExpiredOpenContract(List.of(running, finished)));
        assertTrue(ContractBoard.hasExpiredOpenContract(List.of(running, expired)));
    }
}
