package com.quackers29.businesscraft.contract;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Running totals of goods on their way to each town, so asking does not scan the board. A sale counts
 * from the moment it is won until it is delivered, less what a courier has already handed in; time
 * passing alone never changes a total.
 */
final class InTransitIndex {
    /** What one contract currently adds to the totals. */
    private record Share(UUID townId, String resourceId, long amount) {
    }

    private final Map<UUID, Share> shares = new HashMap<>();
    private final Map<UUID, Map<String, Long>> totals = new HashMap<>();

    /** Replaces whatever this contract added before with its current state. */
    void update(Contract contract) {
        remove(contract.getId());
        if (!(contract instanceof SellContract sc) || sc.getWinningTownId() == null || sc.isDelivered()
                || sc.getResourceId() == null) {
            return;
        }
        long amount = sc.getQuantity() - sc.getDeliveredAmount();
        if (amount <= 0) {
            return;
        }
        shares.put(sc.getId(), new Share(sc.getWinningTownId(), sc.getResourceId(), amount));
        totals.computeIfAbsent(sc.getWinningTownId(), id -> new HashMap<>())
                .merge(sc.getResourceId(), amount, Long::sum);
    }

    void remove(UUID contractId) {
        Share share = shares.remove(contractId);
        if (share == null) {
            return;
        }
        Map<String, Long> town = totals.get(share.townId());
        town.merge(share.resourceId(), -share.amount(), (held, change) -> held + change == 0 ? null : held + change);
        if (town.isEmpty()) {
            totals.remove(share.townId());
        }
    }

    void clear() {
        shares.clear();
        totals.clear();
    }

    long get(UUID townId, String resourceId) {
        Map<String, Long> town = totals.get(townId);
        return town == null ? 0L : town.getOrDefault(resourceId, 0L);
    }
}
