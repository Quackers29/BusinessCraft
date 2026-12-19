package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.data.ContractSavedData;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.town.service.TownStockService;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.UUID;

public class ContractBoard {
    public static final int COURIER_PICKUP_MARGIN = 10;
    /** Minimum delivery window for a courier job, even between adjacent towns. */
    static final long MIN_COURIER_DELIVERY_MILLIS = 120_000L;
    /** Grace period kept alive while a courier is actively handing in cargo (e.g. via hopper). */
    static final long ACTIVE_DELIVERY_GRACE_MILLIS = 60_000L;
    /** Delivered contracts kept in the world save; the oldest are pruned beyond this. */
    public static final int MAX_STORED_HISTORY = 500;

    private static final Logger LOGGER = LoggerFactory.getLogger(ContractBoard.class);
    private static final Map<ServerLevel, ContractBoard> INSTANCES = new HashMap<>();

    private final ContractSavedData savedData;
    private final ServerLevel level;
    private final List<Contract> contracts;
    private final TownResolver towns;
    private final InTransitIndex inTransit = new InTransitIndex();

    /** Town lookup that does not need a {@link ServerLevel}. The simulation uses this. */
    @FunctionalInterface
    public interface TownResolver {
        com.quackers29.businesscraft.town.Town town(UUID id);
    }

    private ContractBoard(ServerLevel level) {
        this.level = level;
        this.savedData = ContractSavedData.get(level);
        this.contracts = this.savedData.getContracts();
        this.contracts.forEach(inTransit::update);
        // The board is anchored to the overworld, but its towns may stand in any dimension.
        this.towns = id -> id == null ? null
                : com.quackers29.businesscraft.town.TownManager.findTown(
                        level.getServer().getAllLevels(), com.quackers29.businesscraft.town.TownManager::get, id);
    }

    private ContractBoard(TownResolver towns) {
        this.level = null;
        this.savedData = null;
        this.contracts = new ArrayList<>();
        this.towns = towns == null ? id -> null : towns;
    }

    /** In-memory board for the headless production simulation. Not stored on a world. */
    public static ContractBoard headless(TownResolver towns) {
        return new ContractBoard(towns);
    }

    /** A headless board holding contracts read back from a save, as after a restart. */
    public static ContractBoard headless(TownResolver towns, List<Contract> saved) {
        ContractBoard board = new ContractBoard(towns);
        board.contracts.addAll(saved);
        board.contracts.forEach(board.inTransit::update);
        return board;
    }

    public static ContractBoard get(ServerLevel level) {
        ServerLevel anchor = ContractBoardAnchor.resolveAnchorLevel(level);
        return INSTANCES.computeIfAbsent(anchor, ContractBoard::new);
    }

    /**
     * Ticks the overworld-anchored {@link ContractBoard} once per server tick.
     * Safe to invoke from per-dimension level tick hooks on both Forge and Fabric.
     */
    public static void tickIfAnchor(ServerLevel level) {
        if (ContractBoardAnchor.isAnchorLevel(level)) {
            get(level).tick(level);
        }
    }

    /** Forgets the board of an unloaded level. */
    public static void evict(ServerLevel level) {
        INSTANCES.remove(level);
    }

    public static void clearInstances() {
        INSTANCES.clear();
    }

    public void addContract(Contract contract) {
        contracts.add(contract);
        inTransit.update(contract);
        markDirty();
        if (contract instanceof SellContract sc) {
            com.quackers29.businesscraft.town.Town issuer = town(sc.getIssuerTownId());
            com.quackers29.businesscraft.api.ProductionTelemetry.get().contract(
                    issuer, sc.getIssuerTownName(), sc.getIssuerTownId().toString(),
                    com.quackers29.businesscraft.api.ProductionTelemetry.ContractStage.LISTED,
                    sc.getId().toString(), sc.getResourceId(), sc.getQuantity(), sc.getPricePerUnit(),
                    "", "");
        }
    }

    public void removeContract(UUID contractId) {
        Contract existing = getContract(contractId);
        boolean removed = contracts.removeIf(c -> c.getId().equals(contractId));
        if (!removed) {
            return;
        }
        inTransit.remove(contractId);
        if (existing instanceof SellContract cancelled) {
            // Cancelling must never strand locked emeralds or goods.
            refundLosingBidders(cancelled);
            refundCourierEscrow(cancelled);
            returnSellerCargo(cancelled);
        }
        markDirty();
        if (existing instanceof SellContract sc && !sc.isCompleted()) {
            com.quackers29.businesscraft.town.Town issuer = town(sc.getIssuerTownId());
            com.quackers29.businesscraft.api.ProductionTelemetry.ContractStage type = sc.isExpired() && sc.getWinningTownId() == null
                    ? com.quackers29.businesscraft.api.ProductionTelemetry.ContractStage.EXPIRED
                    : com.quackers29.businesscraft.api.ProductionTelemetry.ContractStage.CANCELLED;
            com.quackers29.businesscraft.api.ProductionTelemetry.get().contract(
                    issuer, sc.getIssuerTownName(),
                    sc.getIssuerTownId() == null ? "" : sc.getIssuerTownId().toString(),
                    type, sc.getId().toString(), sc.getResourceId(), sc.getQuantity(), sc.getPricePerUnit(),
                    "", "");
        }
    }

    /**
     * Cancels what a town that is going away takes part in. Auctions it issued are removed (bidders
     * refunded) and so are undelivered purchases it won; its bids on other auctions are withdrawn.
     * A sale it made that is already paid for is left to be delivered to the buyer.
     */
    public void cancelContractsForTown(UUID townId) {
        if (townId == null) {
            return;
        }
        for (Contract contract : new ArrayList<>(contracts)) {
            if (!(contract instanceof SellContract sc) || sc.isDelivered()) {
                continue;
            }
            boolean unsettled = !sc.isAuctionClosed() && !sc.isCompleted();
            if (townId.equals(sc.getWinningTownId())) {
                invalidatePickupReward(sc);
                removeContract(sc.getId());
            } else if (unsettled && townId.equals(sc.getIssuerTownId())) {
                removeContract(sc.getId());
            } else if (unsettled && sc.getBids().containsKey(townId)) {
                SellContract.BidEscrow escrow = sc.removeBidEscrow(townId);
                if (escrow != null) {
                    releaseEscrow(town(townId), escrow.total());
                }
                sc.removeBid(townId);
                discardRefundedLeaders(sc);
                markDirty();
            }
        }
    }

    /** Returns the goods of an auction that never settled from the seller's escrow to its stock. */
    private void returnSellerCargo(SellContract sc) {
        if (sc.isAuctionClosed() || sc.isCompleted()) {
            return;
        }
        com.quackers29.businesscraft.town.Town seller = town(sc.getIssuerTownId());
        String resourceId = sc.getResourceId();
        if (seller == null || resourceId == null) {
            return;
        }
        long amount = Math.min(sc.getQuantity(), seller.getEscrowResourceCount(resourceId));
        if (amount > 0) {
            seller.removeEscrowResource(resourceId, amount);
            seller.addResource(resourceId, amount);
        }
    }

    /**
     * Removes every contract from the world's board, unwinding what each still holds, and
     * refreshes players viewing the board.
     *
     * @return how many contracts were removed
     */
    public static int clearAll(ServerLevel level) {
        ContractBoard board = get(level);
        int removed = board.clearAndRefund();
        com.quackers29.businesscraft.town.TownManager.get(board.level).markDirty();
        return removed;
    }

    /**
     * Unsold cargo returns to the seller, bid and courier escrow to the bidders, and sold but
     * undelivered cargo goes to the buyer who already paid for it.
     */
    int clearAndRefund() {
        for (Contract contract : contracts) {
            if (!(contract instanceof SellContract sc)) {
                continue;
            }
            if (sc.getWinningTownId() == null) {
                if (!sc.isCompleted()) {
                    returnSellerCargo(sc);
                }
            } else if (!sc.isDelivered()) {
                if (!sc.isCompleted()) {
                    invalidatePickupReward(sc);
                }
                processContractDelivery(sc, level);
            }
            refundLosingBidders(sc);
            refundCourierEscrow(sc);
        }
        int removed = contracts.size();
        contracts.clear();
        inTransit.clear();
        markDirty();
        return removed;
    }

    /** Call after changing a listed contract from outside the board. */
    public void updateContract(Contract contract) {
        if (getContract(contract.getId()) == contract) {
            inTransit.update(contract);
        }
        markDirty();
    }

    /** Units of a resource a town has won at auction and not yet received. */
    public long getInTransitResourceCount(UUID townId, String resourceId) {
        return inTransit.get(townId, resourceId);
    }

    public Contract getContract(UUID contractId) {
        for (Contract c : contracts) {
            if (c.getId().equals(contractId)) {
                return c;
            }
        }
        return null;
    }

    private com.quackers29.businesscraft.town.Town town(UUID id) {
        if (id == null || towns == null) {
            return null;
        }
        return towns.town(id);
    }

    private void markDirty() {
        if (savedData != null) {
            savedData.setDirty();
        }
    }

    public List<Contract> getContracts() {
        return Collections.unmodifiableList(contracts);
    }

    public float getMarketPrice(String resourceId) {
        return com.quackers29.businesscraft.economy.GlobalMarket.get().getPrice(resourceId);
    }

    public void updateMarketPrice(String resourceId, float quantity, float transactionPrice) {
        com.quackers29.businesscraft.economy.GlobalMarket.get().recordTrade(resourceId, quantity, transactionPrice);
    }

    /**
     * @deprecated Use updateMarketPrice(String, float, float) instead
     */
    @Deprecated
    public void updateMarketPrice(String resourceId, float transactionPrice) {
        updateMarketPrice(resourceId, 1.0f, transactionPrice);
    }

    public void tick(ServerLevel level) {
        if (contracts.isEmpty()) {
            return;
        }
        // Closing works on a copy of the list, so only do it when something has actually expired
        if (hasExpiredOpenContract(contracts)) {
            closeAuctions();
        }

        for (Contract contract : contracts) {
            if (contract instanceof SellContract sc) {
                if (sc.isCompleted() && !sc.isDelivered()) {
                    processContractDelivery(sc, level);
                }
            }
        }

        pruneHistory();
    }

    static boolean hasExpiredOpenContract(List<Contract> contracts) {
        for (Contract contract : contracts) {
            if (!contract.isCompleted() && contract.isExpired()) {
                return true;
            }
        }
        return false;
    }

    /** Drops the oldest delivered contracts beyond {@link #MAX_STORED_HISTORY}. */
    private void pruneHistory() {
        List<Contract> removed = ContractHistoryPruner.prune(contracts,
                MAX_STORED_HISTORY);
        if (!removed.isEmpty()) {
            removed.forEach(c -> inTransit.remove(c.getId()));
            markDirty();
        }
    }

    /**
     * Applies one courier delivery step.
     *
     * @return true if the delivery was accepted (the caller may consume the cargo item);
     *         false if it was rejected (unknown, finished, snail-mail or non-courier contract)
     */
    public boolean processCourierDelivery(UUID contractId, long amount) {
        Contract contract = getContract(contractId);

        if (!(contract instanceof SellContract sc) || amount <= 0) {
            return false;
        }
        if (!sc.isAuctionClosed() || sc.isCompleted() || sc.isDelivered() || sc.isSnailMail()
                || sc.getCourierId() == null) {
            return false;
        }
        amount = Math.min(amount, sc.getQuantity() - sc.getDeliveredAmount());
        if (amount <= 0) {
            return false;
        }

        {
            sc.addDeliveredAmount(amount);
            if (!sc.isDeliveryComplete()) {
                long minExpiry = com.quackers29.businesscraft.util.GameClock.millis() + ACTIVE_DELIVERY_GRACE_MILLIS;
                if (sc.getExpiryTime() < minExpiry) {
                    sc.extendExpiry(ACTIVE_DELIVERY_GRACE_MILLIS);
                }
            }
            inTransit.update(sc);
            markDirty();

            com.quackers29.businesscraft.town.Town destination = town(sc.getWinningTownId());

            if (destination != null && sc.getResourceId() != null) {
                destination.addResource(sc.getResourceId(), amount);
            }

            if (sc.isDeliveryComplete() && !sc.isCompleted()) {
                sc.complete();
                sc.expireNow();
                markDirty();

                com.quackers29.businesscraft.town.Town destTown = town(sc.getWinningTownId());

                if (destTown != null && sc.getCourierId() != null) {
                    if (sc.isSnailMail()) {
                    } else {
                        int rewardAmount = (int) sc.getCourierReward();
                        if (rewardAmount > 0) {
                            net.minecraft.world.item.ItemStack payment = Currency.stack(rewardAmount);
                            List<net.minecraft.world.item.ItemStack> rewards = new ArrayList<>();
                            rewards.add(payment);

                            com.quackers29.businesscraft.town.data.RewardSource source = com.quackers29.businesscraft.town.data.RewardSource.COURIER_DELIVERY;
                            UUID rewardId = destTown.getPaymentBoard().addReward(source, rewards,
                                    sc.getCourierId().toString());

                            if (rewardId != null) {
                                destTown.getPaymentBoard().getRewardById(rewardId).ifPresent(entry -> {
                                    entry.addMetadata("contractId", contractId.toString());
                                });
                                // The courier fee leaves the winner's escrow exactly as it was locked.
                                int escrowed = Math.min(rewardAmount, sc.getEscrowedCourierCost());
                                if (escrowed > 0) {
                                    destTown.removeEscrowResource(Currency.ledgerId(), escrowed);
                                    sc.setEscrowedCourierCost(sc.getEscrowedCourierCost() - escrowed);
                                    reportCourierFee(destTown, sc, escrowed);
                                }
                                destTown.markDirty();
                                LOGGER.info(
                                        "Contract {} delivery completed! Reward {} emeralds added to {} for courier {}",
                                        contractId, rewardAmount, destTown.getName(), sc.getCourierId());
                            }
                        }
                    }
                }
            }
        }
        return true;
    }

    /**
     * A courier collects cargo only in the town's dimension, within its boundary plus
     * {@link #COURIER_PICKUP_MARGIN} blocks.
     */
    static <D> boolean canCollectCargo(D townDimension, D playerDimension, net.minecraft.core.BlockPos playerPos,
            net.minecraft.core.BlockPos townPos, int boundaryRadius) {
        if (!townDimension.equals(playerDimension)) {
            return false;
        }
        double maxDist = (double) boundaryRadius
                + COURIER_PICKUP_MARGIN;
        return playerPos.distSqr(townPos) <= maxDist * maxDist;
    }

    /**
     * Delivery window granted when a courier accepts a job: at least the distance-based time,
     * with a floor so nearby towns and hopper-fed stacks cannot time out mid-delivery.
     */
    static long courierDeliveryDurationMillis(double distance, long quantity) {
        long distanceDuration = (long) (distance
                * ContractConfig.get().courierDeliveryMinutesPerMeter * 60000L);
        long hopperFloor = MIN_COURIER_DELIVERY_MILLIS + Math.max(0L, quantity) * 500L;
        return Math.max(distanceDuration, hopperFloor);
    }

    /**
     * Gives a player the courier job of a won auction that nobody carries yet. The player has to be
     * standing at the seller town.
     */
    public void acceptCourierJob(UUID contractId, UUID courierId, ServerLevel level) {
        if (level == null || !(getContract(contractId) instanceof SellContract sc) || !sc.isAuctionClosed()
                || sc.isCourierAssigned() || sc.isCompleted() || sc.isExpired()) {
            LOGGER.warn("Contract {} has no courier job open for {}", contractId, courierId);
            return;
        }

        net.minecraft.server.level.ServerPlayer player = level.getServer().getPlayerList()
                .getPlayer(courierId);
        if (player == null) {
            LOGGER.warn("Cannot accept courier job: player {} not found", courierId);
            return;
        }

        com.quackers29.businesscraft.town.Town sellerTown = town(sc.getIssuerTownId());

        if (sellerTown == null) {
            LOGGER.warn("Cannot accept courier job: seller town {} not found", sc.getIssuerTownId());
            return;
        }

        // Towns resolve in the board's level, so the courier has to be standing in it.
        if (!canCollectCargo(level.dimension(), player.level().dimension(), player.blockPosition(),
                sellerTown.getPosition(), sellerTown.getBoundaryRadius())) {
            LOGGER.warn("Cannot accept courier job: player {} is not at seller town {}",
                    player.getName().getString(), sellerTown.getName());
            return;
        }

        sc.setCourierId(courierId);
        sc.setCourierAcceptedTime(com.quackers29.businesscraft.util.GameClock.millis());

        double distance = 0;
        com.quackers29.businesscraft.town.Town destTown = town(sc.getWinningTownId());
        if (destTown != null) {
            distance = Math.sqrt(sellerTown.getPosition().distSqr(destTown.getPosition()));
        }
        long deliveryDuration = courierDeliveryDurationMillis(distance, sc.getQuantity());

        sc.extendExpiry(deliveryDuration);
        String destTownName = sc.getWinningTownName() != null ? sc.getWinningTownName() : "Unknown";
        com.quackers29.businesscraft.api.ProductionTelemetry.get().contract(
                sellerTown, sellerTown.getName(), sellerTown.getId().toString(),
                com.quackers29.businesscraft.api.ProductionTelemetry.ContractStage.COURIER_DISPATCHED,
                sc.getId().toString(), sc.getResourceId(), sc.getQuantity(), winningBidPerUnit(sc),
                sc.getWinningTownId() == null ? courierId.toString() : sc.getWinningTownId().toString(),
                destTown == null ? destTownName : destTown.getName());

        grantCourierCargo(sellerTown, sc, courierId, destTownName);
        LOGGER.info("Contract {} courier job accepted by {}", contractId, courierId);

        markDirty();
    }

    /** Puts the contract cargo on the seller's payment board for the courier to collect. */
    void grantCourierCargo(com.quackers29.businesscraft.town.Town sellerTown, SellContract sc, UUID courierId,
            String destTownName) {
        UUID contractId = sc.getId();
        // Cargo is split into stacks of at most the item's max stack size.
        java.util.List<net.minecraft.world.item.ItemStack> rewards = com.quackers29.businesscraft.util.ContractItemHelper
                .createContractItems(
                        sc.getResourceId(),
                        sc.getQuantity(),
                        contractId,
                        sc.getWinningTownId(),
                        destTownName,
                        sellerTown.getName());

        com.quackers29.businesscraft.town.data.RewardSource source = com.quackers29.businesscraft.town.data.RewardSource.COURIER_PICKUP;
        UUID rewardId = sellerTown.getPaymentBoard().addReward(source, rewards,
                courierId.toString());

        if (rewardId != null) {
            sellerTown.getPaymentBoard().getRewardById(rewardId).ifPresent(entry -> {
                entry.addMetadata("contractId", contractId.toString());
            });
            sellerTown.markDirty();
        }
    }

    // Outbid offers remain visible in the bid history after their funds are returned.
    // A withdrawal or a saved auction can bring one of those offers back to the top.
    private static void discardRefundedLeaders(SellContract sc) {
        UUID leader = sc.getHighestBidder();
        while (leader != null && sc.getBidEscrow(leader) == null) {
            sc.removeBid(leader);
            leader = sc.getHighestBidder();
        }
    }

    private void closeAuctions() {
        List<Contract> contractsCopy = new ArrayList<>(contracts);

        for (Contract contract : contractsCopy) {
            if (contract instanceof SellContract sc) {
                if (sc.isExpired() && !sc.isCompleted() && sc.getWinningTownId() == null) {
                    discardRefundedLeaders(sc);
                    if (!sc.getBids().isEmpty()) {
                        UUID highestBidder = sc.getHighestBidder();
                        float highestBid = sc.getHighestBid();

                        if (highestBidder != null) {
                            com.quackers29.businesscraft.town.Town winnerTown = town(highestBidder);
                            com.quackers29.businesscraft.town.Town sellerTown = town(sc.getIssuerTownId());

                            if (winnerTown == null || sellerTown == null) {
                                // Nothing can be traded: abort, refunding bidders and returning the goods.
                                LOGGER.warn("Cancelling auction {}: {} town no longer exists", sc.getId(),
                                        sellerTown == null ? "seller" : "winning");
                                removeContract(sc.getId());
                                continue;
                            }

                            sc.setWinningTown(highestBidder, winnerTown.getName());
                            inTransit.update(sc);
                            sc.setAcceptedBid(highestBid);

                            if (sc.getQuantity() > 0 && highestBid > 0) {
                                float transactionPrice = highestBid / (float) sc.getQuantity();
                                updateMarketPrice(sc.getResourceId(), (float) sc.getQuantity(), transactionPrice);
                            }

                            // The winner's escrow was recorded exactly when the bid was placed.
                            SellContract.BidEscrow winnerEscrow = sc.removeBidEscrow(highestBidder);
                            int bidEscrowed = winnerEscrow == null ? 0 : winnerEscrow.bid();
                            int courierCost = winnerEscrow == null ? 0 : winnerEscrow.courierCost();

                            if (bidEscrowed > 0) {
                                sellerTown.addResource(Currency.ledgerId(), bidEscrowed);
                                winnerTown.removeEscrowResource(Currency.ledgerId(), bidEscrowed);
                            }

                            sellerTown.removeEscrowResource(sc.getResourceId(), sc.getQuantity());

                            // Courier reward (distance based) stays escrowed until delivery resolves it.
                            sc.setEscrowedCourierCost(courierCost);
                            sc.setCourierReward(courierCost);
                            refundLosingBidders(sc);

                            sc.extendExpiry(
                                    (long) (ContractConfig.get().courierAcceptanceMinutes
                                            * 60000L));

                            sellerTown.getContracts().recordAuctionResult(sc.getResourceId(), true);
                            markDirty();
                            com.quackers29.businesscraft.api.ProductionTelemetry.get().contract(
                                    winnerTown, winnerTown.getName(),
                                    highestBidder.toString(),
                                    com.quackers29.businesscraft.api.ProductionTelemetry.ContractStage.WON,
                                    sc.getId().toString(), sc.getResourceId(), sc.getQuantity(),
                                    sc.getQuantity() == 0 ? 0 : highestBid / sc.getQuantity(),
                                    sc.getIssuerTownId() == null ? "" : sc.getIssuerTownId().toString(),
                                    sellerTown.getName());
                        }
                    } else {
                        com.quackers29.businesscraft.town.Town sellerTown = town(sc.getIssuerTownId());
                        if (sellerTown != null) {
                            // Apply supply pressure: failed auction drops price slightly
                            com.quackers29.businesscraft.economy.GlobalMarket.get().recordFailedAuction(sc.getResourceId());
                            sellerTown.getContracts().recordAuctionResult(sc.getResourceId(), false);
                            DebugConfig.debug(LOGGER, DebugConfig.GLOBAL_MARKET,
                                    "Auction {} had no bids: returning {} {} to town {}",
                                    sc.getId(), sc.getQuantity(), sc.getResourceId(), sellerTown.getName());
                        }
                        removeContract(sc.getId()); // returns the escrowed goods
                    }
                }
                else if (sc.isAuctionClosed() && !sc.isSnailMail() && sc.isExpired() && !sc.isCompleted()) {
                    // Either nobody accepted the courier job in time, or a player courier accepted it
                    // and never delivered. Both fall back to snail mail so cargo and escrow resolve.
                    if (sc.isCourierAssigned()) {
                        invalidatePickupReward(sc);
                        LOGGER.info("Contract {} courier {} failed to deliver before expiry; falling back to snail mail",
                                sc.getId(), sc.getCourierId());
                    }
                    sc.setCourierId(SellContract.SNAIL_MAIL_UUID);
                    sc.setCourierAcceptedTime(com.quackers29.businesscraft.util.GameClock.millis());

                    double distance = 0;
                    com.quackers29.businesscraft.town.Town seller = town(sc.getIssuerTownId());
                    com.quackers29.businesscraft.town.Town winner = town(sc.getWinningTownId());
                    if (seller != null && winner != null) {
                        distance = Math.sqrt(seller.getPosition().distSqr(winner.getPosition()));
                    }
                    long smDuration = (long) (distance
                            * ContractConfig.get().snailMailDeliveryMinutesPerMeter
                            * 60000L);

                    sc.extendExpiry(smDuration);

                    com.quackers29.businesscraft.api.ProductionTelemetry.get().contract(
                            seller, seller == null ? sc.getIssuerTownName() : seller.getName(),
                            sc.getIssuerTownId() == null ? "" : sc.getIssuerTownId().toString(),
                            com.quackers29.businesscraft.api.ProductionTelemetry.ContractStage.COURIER_DISPATCHED,
                            sc.getId().toString(), sc.getResourceId(), sc.getQuantity(), winningBidPerUnit(sc),
                            SellContract.SNAIL_MAIL_UUID.toString(), "snail_mail");

                    DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                            "Contract {} assigned to Snail Mail (courier acceptance expired)", sc.getId());
                    markDirty();
                }
                else if (sc.isSnailMail() && sc.isExpired() && !sc.isCompleted()) {
                    // No player carried it, so the postage uses up the courier fee.
                    spendCourierEscrow(sc);
                    sc.complete();
                    markDirty();
                }
            }
        }
    }

    /** Returns {@code amount} emeralds from a town's escrow to its spendable balance. */
    private static void releaseEscrow(com.quackers29.businesscraft.town.Town town, long amount) {
        if (town == null || amount <= 0) {
            return;
        }
        town.removeEscrowResource(Currency.ledgerId(), amount);
        town.addResource(Currency.ledgerId(), amount);
    }

    /** Takes the courier fee out of the winner's escrow for good. */
    private void spendCourierEscrow(SellContract sc) {
        int escrowed = sc.getEscrowedCourierCost();
        com.quackers29.businesscraft.town.Town winner = town(sc.getWinningTownId());
        if (escrowed > 0 && winner != null) {
            winner.removeEscrowResource(Currency.ledgerId(), escrowed);
            sc.setEscrowedCourierCost(0);
            sc.setCourierReward(0);
            reportCourierFee(winner, sc, escrowed);
        }
    }

    /** The winning bid per unit, or 0 before the auction closes. */
    static double winningBidPerUnit(SellContract sc) {
        return sc.getQuantity() <= 0 ? 0.0 : (double) sc.getAcceptedBid() / sc.getQuantity();
    }

    /** Telemetry for a courier fee that left the winner's escrow for good. */
    private static void reportCourierFee(com.quackers29.businesscraft.town.Town winner, SellContract sc, long fee) {
        com.quackers29.businesscraft.api.ProductionTelemetry.get().contract(
                winner, winner.getName(), winner.getId().toString(),
                com.quackers29.businesscraft.api.ProductionTelemetry.ContractStage.COURIER_FEE_PAID,
                sc.getId().toString(), Currency.ledgerId(), fee, 1.0,
                sc.getIssuerTownId() == null ? "" : sc.getIssuerTownId().toString(),
                sc.getIssuerTownName());
    }

    /** Refunds the courier fee still escrowed by the winner when the contract is cancelled. */
    private void refundCourierEscrow(SellContract sc) {
        int escrowed = sc.getEscrowedCourierCost();
        if (escrowed <= 0) {
            return;
        }
        com.quackers29.businesscraft.town.Town winner = town(sc.getWinningTownId());
        if (winner != null) {
            releaseEscrow(winner, escrowed);
            sc.setEscrowedCourierCost(0);
            sc.setCourierReward(0);
        }
    }

    /** Refunds every remaining bid escrow on the contract (bidders that did not win). */
    private void refundLosingBidders(SellContract sc) {
        for (Map.Entry<UUID, SellContract.BidEscrow> entry : new ArrayList<>(sc.getBidEscrows().entrySet())) {
            com.quackers29.businesscraft.town.Town bidderTown = town(entry.getKey());
            if (bidderTown != null) {
                releaseEscrow(bidderTown, entry.getValue().total());
                sc.removeBidEscrow(entry.getKey());
            }
        }
    }

    /** Expires the unclaimed cargo pickup of a contract whose courier forfeited it. */
    private void invalidatePickupReward(SellContract sc) {
        com.quackers29.businesscraft.town.Town seller = town(sc.getIssuerTownId());
        if (seller == null) {
            return;
        }
        String contractId = sc.getId().toString();
        for (com.quackers29.businesscraft.town.data.RewardEntry entry : seller.getPaymentBoard()
                .getRewardsBySource(com.quackers29.businesscraft.town.data.RewardSource.COURIER_PICKUP)) {
            if (contractId.equals(entry.getMetadata().get("contractId"))
                    && entry.getStatus() == com.quackers29.businesscraft.town.data.ClaimStatus.UNCLAIMED) {
                entry.setStatus(com.quackers29.businesscraft.town.data.ClaimStatus.EXPIRED);
            }
        }
        seller.markDirty();
    }

    private void processContractDelivery(SellContract sc, ServerLevel ignoredLevel) {
        sc.setDelivered(true);
        inTransit.update(sc);
        markDirty();

        if (sc.getWinningTownId() == null) {
            return;
        }

        com.quackers29.businesscraft.town.Town buyerTown = town(sc.getWinningTownId());
        com.quackers29.businesscraft.town.Town sellerTown = town(sc.getIssuerTownId());

        if (buyerTown != null) {
            long amountRemaining = sc.getQuantity() - sc.getDeliveredAmount();
            if (amountRemaining > 0) {
                buyerTown.addResource(sc.getResourceId(), amountRemaining);
            }
        }
        com.quackers29.businesscraft.api.ProductionTelemetry.get().contract(
                buyerTown, buyerTown == null ? "" : buyerTown.getName(),
                sc.getWinningTownId().toString(),
                com.quackers29.businesscraft.api.ProductionTelemetry.ContractStage.DELIVERED,
                sc.getId().toString(), sc.getResourceId(), sc.getQuantity(), winningBidPerUnit(sc),
                sc.getIssuerTownId() == null ? "" : sc.getIssuerTownId().toString(),
                sellerTown == null ? sc.getIssuerTownName() : sellerTown.getName());
    }

    public void addBid(UUID contractId, UUID bidder, float amount, ServerLevel level) {
        Contract contract = getContract(contractId);
        if (contract != null) {
            if (contract instanceof SellContract sc) {
                if (sc.isAuctionClosed() || sc.isExpired()) {
                    LOGGER.warn("Cannot place bid on closed or expired contract {}", contractId);
                    return;
                }

                com.quackers29.businesscraft.town.Town bidderTown = town(bidder);
                com.quackers29.businesscraft.town.Town sellerTown = town(sc.getIssuerTownId());

                if (bidderTown == null) {
                    LOGGER.warn("Cannot place bid: bidder town {} not found", bidder);
                    return;
                }

                if (bidder.equals(contract.getIssuerTownId())) {
                    LOGGER.warn("Town {} attempted to bid on their own contract {}", bidderTown.getName(), contractId);
                    return;
                }

                UUID previousHighestBidder = contract.getHighestBidder();

                int courierCost = calculateCourierCost(bidderTown, sellerTown);

                // Reject NaN, non-positive and amounts whose escrow would not fit the int escrow fields.
                if (!(amount > 0f) || Math.ceil(amount) > (double) Integer.MAX_VALUE - courierCost) {
                    LOGGER.warn("Town {} placed an invalid bid amount {} on contract {}", bidderTown.getName(), amount,
                            contractId);
                    return;
                }

                float roundedAmount = (float) Math.ceil(amount);

                // A bidder can only raise their own bid, otherwise the escrow and the bid would disagree.
                Float ownPreviousBid = contract.getBids().get(bidder);
                if (ownPreviousBid != null && roundedAmount <= ownPreviousBid) {
                    LOGGER.warn("Town {} must raise its bid on contract {} above {}", bidderTown.getName(), contractId,
                            ownPreviousBid);
                    return;
                }

                // Only the difference to what this bidder already has escrowed has to be paid.
                SellContract.BidEscrow existingEscrow = sc.getBidEscrow(bidder);
                SellContract.BidEscrow newEscrow = new SellContract.BidEscrow((int) roundedAmount, courierCost);
                long deltaRequired = newEscrow.total() - (existingEscrow == null ? 0L : existingEscrow.total());

                long availableEmeralds = bidderTown.getResourceCount(Currency.ledgerId());
                if (availableEmeralds < deltaRequired) {
                    LOGGER.warn("Town {} cannot afford a bid of {} on contract {} ({} emeralds available, {} needed)",
                            bidderTown.getName(), roundedAmount, contractId, availableEmeralds, deltaRequired);
                    return;
                }

                contract.addBid(bidder, bidderTown.getName(), roundedAmount);
                sc.setBidEscrow(bidder, newEscrow);

                bidderTown.addResource(Currency.ledgerId(), -deltaRequired);
                bidderTown.addEscrowResource(Currency.ledgerId(), deltaRequired);

                // The previous leader is refunded exactly what it escrowed, but only if it was actually outbid.
                if (previousHighestBidder != null && !previousHighestBidder.equals(contract.getHighestBidder())) {
                    SellContract.BidEscrow previousEscrow = sc.getBidEscrow(previousHighestBidder);
                    com.quackers29.businesscraft.town.Town previousTown = town(previousHighestBidder);
                    if (previousEscrow != null && previousTown != null) {
                        releaseEscrow(previousTown, previousEscrow.total());
                        sc.removeBidEscrow(previousHighestBidder);
                    }
                }

                markDirty();
                com.quackers29.businesscraft.api.ProductionTelemetry.get().contract(
                        bidderTown, bidderTown.getName(), bidderTown.getId().toString(),
                        com.quackers29.businesscraft.api.ProductionTelemetry.ContractStage.BID,
                        sc.getId().toString(), sc.getResourceId(), sc.getQuantity(), roundedAmount / Math.max(1L, sc.getQuantity()),
                        sc.getIssuerTownId() == null ? "" : sc.getIssuerTownId().toString(),
                        sellerTown == null ? sc.getIssuerTownName() : sellerTown.getName());
            }
        }
    }

    public static int calculateCourierCost(com.quackers29.businesscraft.town.Town town1,
            com.quackers29.businesscraft.town.Town town2) {
        if (town1 == null || town2 == null) {
            return 0;
        }
        double distance = Math.sqrt(town1.getPosition().distSqr(town2.getPosition()));
        return (int) Math.ceil(distance / ContractConfig.get().courierBlocksPerEmerald);
    }
}
