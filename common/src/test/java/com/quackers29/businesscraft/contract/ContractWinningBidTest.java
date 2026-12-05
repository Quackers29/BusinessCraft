package com.quackers29.businesscraft.contract;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Dispatch and delivery telemetry report the winning bid, not the seller's asking price. */
class ContractWinningBidTest {
    @Test
    void perUnitPriceIsTheAcceptedBidOverTheQuantity() {
        SellContract sc = new SellContract(UUID.randomUUID(), "Seller", 60_000L, "food", 10, 0.5f);
        assertEquals(0.0, ContractBoard.winningBidPerUnit(sc));
        sc.setAcceptedBid(158f);
        assertEquals(15.8, ContractBoard.winningBidPerUnit(sc), 1e-6);
    }
}
