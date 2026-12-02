package com.quackers29.businesscraft.contract;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Caps how many delivered (history) contracts are kept in the board and world save. */
public final class ContractHistoryPruner {
    private ContractHistoryPruner() {
    }

    /**
     * Removes the oldest delivered contracts so at most {@code maxDelivered} remain.
     * Active contracts (auction, courier phase) are never touched.
     *
     * @return the contracts that were removed
     */
    public static List<Contract> prune(List<Contract> contracts, int maxDelivered) {
        int deliveredCount = 0;
        for (Contract contract : contracts) {
            if (contract instanceof SellContract sc && sc.isDelivered()) {
                deliveredCount++;
            }
        }
        if (deliveredCount <= Math.max(0, maxDelivered)) {
            return List.of(); // the usual case, run every tick, so nothing is allocated
        }
        List<Contract> delivered = new ArrayList<>();
        for (Contract contract : contracts) {
            if (contract instanceof SellContract sc && sc.isDelivered()) {
                delivered.add(contract);
            }
        }
        int excess = delivered.size() - Math.max(0, maxDelivered);
        delivered.sort(Comparator.comparingLong(Contract::getCreationTime));
        List<Contract> removed = new ArrayList<>(delivered.subList(0, excess));
        contracts.removeAll(removed);
        return removed;
    }
}
