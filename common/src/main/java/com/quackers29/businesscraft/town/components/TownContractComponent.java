package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.contract.Contract;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.ContractPricing;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.service.TownStockService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;

public class TownContractComponent implements TownComponent {
    private static final int CHECK_INTERVAL_TICKS = 100;
    private static final long BID_DELAY_MILLIS = 1000;

    private static final Logger LOGGER = LoggerFactory.getLogger(TownContractComponent.class);

    private final Town town;
    private long lastContractCheckTime = 0;

    // Helper to check if we are currently selling a resource (Active Sell Contract)
    /**
     * Whether the town has an open auction for this resource and is not pausing its relisting: it is selling
     * it, so its producers keep their labour above the sell target.
     */
    public boolean isListingForSale(String resourceId) {
        if (isRelistPaused(resourceId)) {
            return false;
        }
        ContractBoard board = board();
        return board != null && isSellingResource(resourceId, board);
    }

    /**
     * Whether another town has an open auction for this resource: the town could buy it now. A won auction waiting
     * for its courier is not open, even though its expiry was pushed back for the courier.
     */
    public boolean isOnSaleElsewhere(String resourceId) {
        ContractBoard board = board();
        return board != null && board.getContracts().stream()
                .anyMatch(c -> c instanceof SellContract sc &&
                        !sc.getIssuerTownId().equals(town.getId()) &&
                        resourceId.equals(sc.getResourceId()) &&
                        !sc.isAuctionClosed() && !sc.isExpired() && !sc.isCompleted());
    }

    private boolean isSellingResource(String resourceId, ContractBoard board) {
        return board.getContracts().stream()
                .anyMatch(c -> c instanceof SellContract sc &&
                        sc.getIssuerTownId().equals(town.getId()) &&
                        resourceId.equals(sc.getResourceId()) &&
                        !sc.isAuctionClosed() && !sc.isExpired() && !sc.isCompleted());
    }

    // Helper to check if we are currently buying a resource (Highest Bidder)
    private boolean isBuyingResource(String resourceId, ContractBoard board) {
        return board.getContracts().stream()
                .anyMatch(c -> c instanceof SellContract sc &&
                        town.getId().equals(sc.getHighestBidder()) &&
                        resourceId.equals(sc.getResourceId()) &&
                        !sc.isExpired() && !sc.isCompleted());
    }

    public TownContractComponent(Town town) {
        this.town = town;
    }

    private com.quackers29.businesscraft.town.TownManager manager() {
        for (com.quackers29.businesscraft.town.TownManager manager : com.quackers29.businesscraft.town.TownManager
                .getAllInstances()) {
            if (manager.getTown(town.getId()) != null) {
                return manager;
            }
        }
        return null;
    }

    private ContractBoard board() {
        com.quackers29.businesscraft.town.TownManager manager = manager();
        return manager == null ? null : manager.activeContractBoard();
    }

    private java.util.Map<UUID, Long> pendingBids = new java.util.HashMap<>();
    /** Unsold auctions in a row, by resource. */
    private final java.util.Map<String, Integer> unsoldInRow = new java.util.TreeMap<>();
    /** Unsold auctions of each resource since its last sale: each one lowers the next asking price. */
    private final java.util.Map<String, Integer> unsoldSinceSale = new java.util.TreeMap<>();
    /** When each paused resource may be listed again (game-clock millis). */
    private final java.util.Map<String, Long> relistPausedUntil = new java.util.TreeMap<>();

    @Override
    public void tick() {
        long currentTime = com.quackers29.businesscraft.util.GameClock.millis();

        // Process pending bids every tick (or every few ticks)
        processPendingBids(currentTime);

        // Check every CHECK_INTERVAL_TICKS
        if (currentTime - lastContractCheckTime < CHECK_INTERVAL_TICKS * 50L) { // 50ms per tick approx
            return;
        }

        lastContractCheckTime = currentTime;

        town.getProduction().withCachedRates(() -> {
            tryCreateContract();
            town.getProduction().clearRates();
            scanForBids(currentTime);
        });
    }

    private void processPendingBids(long currentTime) {
        if (pendingBids.isEmpty())
            return;

        com.quackers29.businesscraft.town.TownManager manager = manager();
        ContractBoard board = board();
        if (manager == null || board == null) {
            return;
        }
        net.minecraft.server.level.ServerLevel level = manager.getLevel();

        java.util.Iterator<java.util.Map.Entry<UUID, Long>> iterator = pendingBids.entrySet().iterator();
        while (iterator.hasNext()) {
            java.util.Map.Entry<UUID, Long> entry = iterator.next();
            if (currentTime < entry.getValue()) {
                continue;
            }
            iterator.remove();

            // Judged again: stock, emeralds and the highest bid may have changed during the delay
            if (board.getContract(entry.getKey()) instanceof SellContract sc) {
                // Random variation of up to 5% either way
                float jitter = (float) (com.quackers29.businesscraft.util.BcRandom.nextDouble() * 0.10f) - 0.05f;
                ContractPricing.Bid quote = bidFor(sc, manager, board, jitter);
                int bid = quote.amount();
                if (bid > 0) {
                    com.quackers29.businesscraft.api.ProductionTelemetry.get().priceLimit(town, "bid",
                            sc.getId().toString(), sc.getResourceId(), bid, quote.limit().limit(),
                            ownCostOf(sc.getResourceId(), sc.getQuantity()), quote.limit().reason());
                    board.addBid(sc.getId(), town.getId(), bid, level);
                    DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                            "Town {} bid {} on contract {} (after delay)",
                            town.getName(), bid, sc.getId());
                }
            }
        }
    }

    private void scanForBids(long currentTime) {
        com.quackers29.businesscraft.town.TownManager manager = manager();
        ContractBoard board = board();
        if (manager == null || board == null) {
            return;
        }

        for (Contract contract : board.getContracts()) {
            if (contract instanceof SellContract sc && !pendingBids.containsKey(sc.getId())
                    && bidFor(sc, manager, board, 0f).amount() > 0) {
                // Schedule bid with 1s delay
                pendingBids.put(sc.getId(), currentTime + BID_DELAY_MILLIS);
            }
        }
    }

    private static final ContractPricing.Bid NO_BID = new ContractPricing.Bid(0,
            new com.quackers29.businesscraft.contract.PriceLimit(0, com.quackers29.businesscraft.contract.PriceLimit.COST));

    /** What this town would bid on an auction right now (amount 0 if it should not or cannot), with its limit. */
    private ContractPricing.Bid bidFor(SellContract sc, com.quackers29.businesscraft.town.TownManager manager,
            ContractBoard board, float jitter) {
        if (sc.getIssuerTownId().equals(town.getId()) || sc.isExpired() || sc.isAuctionClosed()
                || town.getId().equals(sc.getHighestBidder())) {
            return NO_BID;
        }
        String resourceId = sc.getResourceId();
        // Never buy what we are selling, or what would not fit in storage
        if (ResourceRegistry.get(resourceId) == null || isSellingResource(resourceId, board)
                || !hasRoomFor(resourceId, sc.getQuantity())) {
            return NO_BID;
        }

        long stock = town.getResourceCount(resourceId);
        float threshold = (float) town.getReserves().buyTarget(resourceId);
        boolean wanted = town.getWantedResources().containsKey(resourceId);
        double askTotal = (double) sc.getPricePerUnit() * sc.getQuantity();
        double ownCost = ownCostOf(resourceId, sc.getQuantity());
        boolean need = stock < threshold || wanted;
        // Make or buy: below the sell target, a lot cheaper than making it here is worth buying
        boolean cheaper = stock < town.getReserves().sellTarget(resourceId) && askTotal < ownCost;
        if (!need && !cheaper) {
            return NO_BID;
        }

        return ContractPricing.quote(
                board.getMarketPrice(resourceId) * sc.getQuantity(),
                ContractPricing.needRatio(stock, threshold, wanted),
                wanted,
                sc.getHighestBid(),
                ContractBoard.calculateCourierCost(town, manager.getTown(sc.getIssuerTownId())),
                town.getResourceCount(Currency.ledgerId()),
                jitter, askTotal, ownCost, urgency(resourceId, wanted));
    }

    /**
     * How urgently this town needs a resource it may buy, 0 to 1: 1 when wanted for research, otherwise from how
     * long its own production takes to refill the shortfall ({@code economy.refillHours}). 0 when
     * {@code economy.urgencyBuying} is off.
     */
    public double urgency(String resourceId, boolean wanted) {
        if (!com.quackers29.businesscraft.config.EconomyConfig.get().urgencyBuying) {
            return 0;
        }
        return wanted ? 1.0 : town.getReserves().urgency(resourceId);
    }

    /** This town's own cost of making {@code quantity} units, NaN when it cannot make the resource. */
    public double ownCostOf(String resourceId, long quantity) {
        return town.getCosts().unitCost(resourceId) * quantity;
    }

    /**
     * The most this town pays for {@code quantity} units: what making them would cost it, or no limit of its own
     * (only its budget) when it cannot make the resource.
     */
    public double bidCeiling(String resourceId, long quantity) {
        double cost = town.getCosts().unitCost(resourceId);
        return Double.isNaN(cost) ? Double.POSITIVE_INFINITY : cost * quantity;
    }

    private long previousSales(String resourceId, ContractBoard board) {
        return board.getContracts().stream()
                .filter(c -> c instanceof SellContract sc &&
                        sc.getIssuerTownId().equals(town.getId()) &&
                        resourceId.equals(sc.getResourceId()) &&
                        sc.getWinningTownId() != null)
                .count();
    }

    private void tryCreateContract() {
        ContractBoard board = board();
        if (board == null) {
            return;
        }
        long activeCount = board.getContracts().stream()
                .filter(c -> c instanceof SellContract sc &&
                        sc.getIssuerTownId().equals(town.getId()) &&
                        !sc.isExpired() && !sc.isCompleted())
                .count();

        if (activeCount >= ContractConfig.get().maxActivePerTown) {
            return;
        }

        // Check all resources for excess (excluding currency)
        String currency = Currency.ledgerId();
        for (String resourceId : List.copyOf(town.getAllResources().keySet())) {
            // Skip emeralds - they are the currency
            if (resourceId.equals(currency)) {
                continue;
            }

            // Only create contracts for registered resources
            if (ResourceRegistry.get(resourceId) == null) {
                continue;
            }

            checkAndCreateContract(board, resourceId);
        }
    }

    private boolean hasRoomFor(String resourceId, long quantity) {
        return town.getStockService().fits(resourceId, quantity, getInTransitResourceCount(resourceId));
    }

    private void checkAndCreateContract(ContractBoard board, String resourceId) {
        // Check if already at max contracts
        long activeCount = board.getContracts().stream()
                .filter(c -> c instanceof SellContract sc &&
                        sc.getIssuerTownId().equals(town.getId()) &&
                        !sc.isExpired() && !sc.isCompleted())
                .count();

        if (activeCount >= ContractConfig.get().maxActivePerTown) {
            return;
        }

        // Unsold auctions in a row: wait before listing it again
        if (isRelistPaused(resourceId)) {
            return;
        }

        // Use TOTAL count (Available + Escrow) for decision making
        long resourceCount = town.getTotalResourceCount(resourceId);

        float cap = town.getStorageCap(resourceId);
        double[] targets = town.getReserves().targets(resourceId);
        float excessThreshold = (float) targets[1];

        // Above the sell target and not running down
        if (resourceCount > excessThreshold && town.getReserves().netPerHour(resourceId) >= 0) {
            // Check if town already has an active contract for this resource
            if (isSellingResource(resourceId, board)) {
                DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                        "Town {} already has an active {} contract, skipping creation",
                        town.getName(), resourceId);
                return;
            }

            // Avoid conflict: Don't SELL if we are currently BUYING this resource (Highest
            // Bidder)
            if (isBuyingResource(resourceId, board)) {
                DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                        "Town {} is currently buying {}, skipping contract creation (Mutual Exclusion)",
                        town.getName(), resourceId);
                return;
            }

            // Create a sell contract for excess resource
            // Target stock is halfway between the buy and sell targets
            float minThreshold = (float) targets[0];
            float targetStock = minThreshold + ((excessThreshold - minThreshold) / 2);

            long sellQuantity = resourceCount - (long) targetStock;
            // Lots start small and grow as they sell
            sellQuantity = Math.min(sellQuantity, ContractPricing.lotLimit(previousSales(resourceId, board),
                    ContractConfig.get().maxSellQuantity));

            // CRITICAL FIX: Ensure we actually have these items AVAILABLE (not just in
            // Total/Escrow)
            // If we assume we have them but they are all in escrow, addResource will clamp
            // to 0
            // but addEscrow will add them, creating infinite resources.
            long availableCount = town.getResourceCount(resourceId);
            if (sellQuantity > availableCount) {
                sellQuantity = availableCount;
            }

            if (sellQuantity <= 0) {
                DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                        "Insufficient available resources for {} (Count: {} - Target: {} = {}), skipping contract creation",
                        resourceId, resourceCount, targetStock, sellQuantity);
                return;
            }
            // How far into the room above the excess threshold the stock has climbed
            float scalingRange = Math.max(1.0f, cap - excessThreshold);
            float excessRatio = (resourceCount - excessThreshold) / scalingRange;

            // Random variation of up to 5% either way
            float jitter = (float) (com.quackers29.businesscraft.util.BcRandom.nextDouble() * 0.10f) - 0.05f;
            // A town short of money cuts its opening ask the way a full store does
            float discount = Math.max(excessRatio, (float) cashPressure());
            float pricePerUnit = askingPrice(resourceId,
                    ContractPricing.sellUnitPrice(board.getMarketPrice(resourceId), discount, jitter));
            com.quackers29.businesscraft.contract.PriceLimit floor = askLimit(resourceId);
            com.quackers29.businesscraft.api.ProductionTelemetry.get().priceLimit(town, "ask", null, resourceId,
                    pricePerUnit, floor.limit(), sellerFloor(resourceId), floor.reason());
            SellContract contract = new SellContract(
                    town.getId(),
                    town.getName(),
                    (long) (ContractConfig.get().auctionDurationMinutes * 60000L),
                    resourceId,
                    sellQuantity,
                    pricePerUnit);

            board.addContract(contract);

            // ESCROW: Move items from Available to Escrow
            town.addResource(resourceId, -sellQuantity);
            town.addEscrowResource(resourceId, sellQuantity);

            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                    "Town {} created sell contract for {} {} (moved to escrow)",
                    town.getName(), sellQuantity, resourceId);
        }
    }

    /**
     * Records how one of this town's auctions ended. A sale clears the counts; {@code
     * contracts.relistMaxFailures} unsold auctions in a row stop the town listing that resource for
     * {@code contracts.relistPauseMinutes}, doubling on consecutive pauses without a sale (up to 16x).
     */
    public void recordAuctionResult(String resourceId, boolean sold) {
        if (resourceId == null) {
            return;
        }
        if (sold) {
            unsoldInRow.remove(resourceId);
            unsoldSinceSale.remove(resourceId);
            relistPausedUntil.remove(resourceId);
            town.markDirty();
            return;
        }
        int sinceSale = unsoldSinceSale.merge(resourceId, 1, Integer::sum);
        int failures = unsoldInRow.merge(resourceId, 1, Integer::sum);
        int max = ContractConfig.get().relistMaxFailures;
        if (max > 0 && failures >= max) {
            unsoldInRow.remove(resourceId);
            int shift = Math.min(Math.max(0, (sinceSale / max) - 1), 4); // 1x, 2x, 4x, 8x, 16x
            double pauseMinutes = ContractConfig.get().relistPauseMinutes * (1L << shift);
            long until = com.quackers29.businesscraft.util.GameClock.millis()
                    + (long) (pauseMinutes * 60000L);
            relistPausedUntil.put(resourceId, until);
            com.quackers29.businesscraft.api.ProductionTelemetry.get().relistPaused(town, resourceId, failures);
        }
        town.markDirty();
    }

    /** Whether the town is waiting before it lists this resource again. */
    public boolean isRelistPaused(String resourceId) {
        Long until = relistPausedUntil.get(resourceId);
        if (until == null) {
            return false;
        }
        if (com.quackers29.businesscraft.util.GameClock.millis() >= until) {
            relistPausedUntil.remove(resourceId);
            return false;
        }
        return true;
    }

    /** Unsold auctions in a row per resource, for saving. */
    public java.util.Map<String, Integer> getUnsoldInRow() {
        return java.util.Collections.unmodifiableMap(unsoldInRow);
    }

    /** Game-clock millis each paused resource may be listed again, for saving. */
    public java.util.Map<String, Long> getRelistPausedUntil() {
        return java.util.Collections.unmodifiableMap(relistPausedUntil);
    }

    /** Replaces the relist counts and pauses with stored ones. */
    public void restoreRelist(java.util.Map<String, Integer> unsold, java.util.Map<String, Long> pausedUntil) {
        restoreRelist(unsold, pausedUntil, java.util.Map.of());
    }

    /** Replaces the relist counts, pauses and price drops with stored ones. */
    public void restoreRelist(java.util.Map<String, Integer> unsold, java.util.Map<String, Long> pausedUntil,
            java.util.Map<String, Integer> sinceSale) {
        unsoldInRow.clear();
        unsoldInRow.putAll(unsold);
        relistPausedUntil.clear();
        relistPausedUntil.putAll(pausedUntil);
        unsoldSinceSale.clear();
        unsoldSinceSale.putAll(sinceSale);
    }

    /** Unsold auctions per resource since its last sale, for saving. */
    public java.util.Map<String, Integer> getUnsoldSinceSale() {
        return java.util.Collections.unmodifiableMap(unsoldSinceSale);
    }

    /**
     * Asking price per unit: {@code base} lowered by {@code contracts.relistPriceDrop} for each unsold auction
     * since the last sale, never below this town's selling floor ({@link #askLimit}).
     */
    public float askingPrice(String resourceId, float base) {
        int unsold = unsoldSinceSale.getOrDefault(resourceId, 0);
        double ask = base * Math.pow(1.0 - ContractConfig.get().relistPriceDrop, unsold);
        return (float) Math.max(ask, askLimit(resourceId).limit());
    }

    /**
     * The least this town takes per unit: its own cost of making the resource (0 when it cannot make it), lowered
     * by its selling pressure ({@link #sellingPressure}), never below {@code contracts.minSellPrice}.
     */
    public com.quackers29.businesscraft.contract.PriceLimit askLimit(String resourceId) {
        double cost = sellerFloor(resourceId);
        double storage = storagePressure(resourceId);
        double cash = cashPressure();
        double pressure = Math.max(storage, cash);
        double floor = Math.max(cost * (1 - pressure), ContractConfig.get().minSellPrice);
        String reason = pressure <= 0 ? com.quackers29.businesscraft.contract.PriceLimit.COST
                : storage >= cash ? com.quackers29.businesscraft.contract.PriceLimit.STORAGE
                        : com.quackers29.businesscraft.contract.PriceLimit.CASH;
        return new com.quackers29.businesscraft.contract.PriceLimit(floor, reason);
    }

    /** This town's own cost of making one unit, 0 when it cannot make it. */
    public double sellerFloor(String resourceId) {
        double cost = town.getCosts().unitCost(resourceId);
        return Double.isNaN(cost) ? 0.0 : cost;
    }

    /** The larger of storage and cash pressure, 0 to 1. */
    public double sellingPressure(String resourceId) {
        return Math.max(storagePressure(resourceId), cashPressure());
    }

    /**
     * 0 until the stock (held and escrowed) reaches the higher of the sell target and
     * {@code contracts.distressStoragePercent} of the storage cap, then rising to 1 at the cap. 0 when
     * {@code economy.distressSelling} is off.
     */
    public double storagePressure(String resourceId) {
        if (!com.quackers29.businesscraft.config.EconomyConfig.get().distressSelling) {
            return 0;
        }
        double cap = town.getStorageCap(resourceId);
        if (!(cap > 0) || cap >= Float.MAX_VALUE) {
            return 0;
        }
        double start = Math.max(town.getReserves().sellTarget(resourceId),
                cap * ContractConfig.get().distressStoragePercent / 100.0);
        if (start >= cap) {
            return 0;
        }
        double stock = town.getTotalResourceCount(resourceId);
        return Math.max(0, Math.min(1, (stock - start) / (cap - start)));
    }

    /**
     * How short of money this town is, 0 to 1: 1 when it wants money for research, otherwise 0 at its money buy
     * target rising to 1 with none. 0 when {@code economy.distressSelling} is off.
     */
    public double cashPressure() {
        if (!com.quackers29.businesscraft.config.EconomyConfig.get().distressSelling) {
            return 0;
        }
        String money = Currency.ledgerId();
        return ContractPricing.needRatio(town.getResourceCount(money), (float) town.getReserves().buyTarget(money),
                town.getWantedResources().containsKey(money));
    }

    public long getLastContractCheckTime() {
        return lastContractCheckTime;
    }

    public void restoreLastContractCheckTime(long time) {
        lastContractCheckTime = time;
    }

    public long getInTransitResourceCount(String resourceId) {
        ContractBoard board = board();
        return board == null ? 0 : board.getInTransitResourceCount(town.getId(), resourceId);
    }
}
