package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.data.ContractSavedData;
import com.quackers29.businesscraft.debug.DebugConfig;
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
    private static final Logger LOGGER = LoggerFactory.getLogger(ContractBoard.class);
    private static final Map<ServerLevel, ContractBoard> INSTANCES = new HashMap<>();

    private final ContractSavedData savedData;
    private final ServerLevel level;
    private final List<Contract> contracts;
    private final TownResolver towns;

    /** Town lookup that does not need a {@link ServerLevel}. The simulation uses this. */
    @FunctionalInterface
    public interface TownResolver {
        com.quackers29.businesscraft.town.Town town(UUID id);
    }

    private ContractBoard(ServerLevel level) {
        this.level = level;
        this.savedData = ContractSavedData.get(level);
        this.contracts = this.savedData.getContracts();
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
        markDirty();
        broadcastUpdate();
        if (contract instanceof SellContract sc) {
            com.quackers29.businesscraft.town.Town issuer = town(sc.getIssuerTownId());
            com.quackers29.businesscraft.debug.production.ProductionEvents.contract(
                    issuer, sc.getIssuerTownName(), sc.getIssuerTownId().toString(),
                    com.quackers29.businesscraft.debug.production.ProductionEvent.CONTRACT_LISTED,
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
        if (existing instanceof SellContract cancelled) {
            // Cancelling must never strand locked emeralds or goods.
            refundLosingBidders(cancelled);
            refundCourierEscrow(cancelled);
            returnSellerCargo(cancelled);
        }
        markDirty();
        broadcastUpdate();
        if (existing instanceof SellContract sc && !sc.isCompleted()) {
            com.quackers29.businesscraft.town.Town issuer = town(sc.getIssuerTownId());
            String type = sc.isExpired() && sc.getWinningTownId() == null
                    ? com.quackers29.businesscraft.debug.production.ProductionEvent.CONTRACT_EXPIRED
                    : com.quackers29.businesscraft.debug.production.ProductionEvent.CONTRACT_CANCELLED;
            com.quackers29.businesscraft.debug.production.ProductionEvents.contract(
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
                markDirty();
                broadcastUpdate();
            }
        }
    }

    /** Returns the goods of an auction that never settled from the seller's escrow to its stock. */
    private void returnSellerCargo(SellContract sc) {
        if (sc.isAuctionClosed() || sc.isCompleted()) {
            return;
        }
        com.quackers29.businesscraft.town.Town seller = town(sc.getIssuerTownId());
        net.minecraft.world.item.Item item = com.quackers29.businesscraft.util.ContractItemHelper
                .getBaseItemForResource(sc.getResourceId());
        if (seller == null || item == null || item == net.minecraft.world.item.Items.PAPER) {
            return;
        }
        long amount = Math.min(sc.getQuantity(), seller.getEscrowResourceCount(item));
        if (amount > 0) {
            seller.removeEscrowResource(item, amount);
            seller.addResource(item, amount);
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
        markDirty();
        broadcastUpdate();
        return removed;
    }

    public void updateContract(Contract contract) {
        markDirty();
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

    public Map<String, Float> getAllMarketPrices() {
        Map<String, Float> merged = new HashMap<>(
                com.quackers29.businesscraft.production.ProductionRegistry.getAllEstimatedValues());
        merged.putAll(com.quackers29.businesscraft.economy.GlobalMarket.get().getPrices());
        return Collections.unmodifiableMap(merged);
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

    /** Drops the oldest delivered contracts beyond {@code contracts.maxStoredHistory}. */
    private void pruneHistory() {
        List<Contract> removed = ContractHistoryPruner.prune(contracts,
                com.quackers29.businesscraft.config.ConfigLoader.contractMaxStoredHistory);
        if (!removed.isEmpty()) {
            markDirty();
            broadcastUpdate();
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
            markDirty();
            broadcastUpdate();

            com.quackers29.businesscraft.town.Town destination = town(sc.getWinningTownId());

            if (destination != null && sc.getResourceId() != null) {
                net.minecraft.world.item.Item resourceItem = com.quackers29.businesscraft.util.ContractItemHelper
                        .getBaseItemForResource(sc.getResourceId());
                if (resourceItem != net.minecraft.world.item.Items.PAPER) {
                    destination.addResource(resourceItem, amount);
                }
            }

            if (sc.isDeliveryComplete() && !sc.isCompleted()) {
                sc.complete();
                sc.expireNow();
                markDirty();
                broadcastUpdate();

                com.quackers29.businesscraft.town.Town destTown = town(sc.getWinningTownId());

                if (destTown != null && sc.getCourierId() != null) {
                    if (sc.isSnailMail()) {
                    } else {
                        int rewardAmount = (int) sc.getCourierReward();
                        if (rewardAmount > 0) {
                            net.minecraft.world.item.ItemStack emeralds = new net.minecraft.world.item.ItemStack(
                                    net.minecraft.world.item.Items.EMERALD, rewardAmount);
                            List<net.minecraft.world.item.ItemStack> rewards = new ArrayList<>();
                            rewards.add(emeralds);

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
                                    destTown.removeEscrowResource(net.minecraft.world.item.Items.EMERALD, escrowed);
                                    sc.setEscrowedCourierCost(sc.getEscrowedCourierCost() - escrowed);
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
     * {@code contracts.courierPickupMargin} blocks.
     */
    static <D> boolean canCollectCargo(D townDimension, D playerDimension, net.minecraft.core.BlockPos playerPos,
            net.minecraft.core.BlockPos townPos, int boundaryRadius) {
        if (!townDimension.equals(playerDimension)) {
            return false;
        }
        double maxDist = (double) boundaryRadius
                + Math.max(0, com.quackers29.businesscraft.config.ConfigLoader.contractCourierPickupMargin);
        return playerPos.distSqr(townPos) <= maxDist * maxDist;
    }

    private void handleCourierAcceptance(SellContract sc, UUID contractId, UUID courierId, ServerLevel level) {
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
        long deliveryDuration = (long) (distance
                * com.quackers29.businesscraft.config.ConfigLoader.contractCourierDeliveryMinutesPerMeter * 60000L);

        sc.extendExpiry(deliveryDuration);
        String destTownName = sc.getWinningTownName() != null ? sc.getWinningTownName() : "Unknown";
        com.quackers29.businesscraft.debug.production.ProductionEvents.contract(
                sellerTown, sellerTown.getName(), sellerTown.getId().toString(),
                com.quackers29.businesscraft.debug.production.ProductionEvent.CONTRACT_COURIER_DISPATCHED,
                sc.getId().toString(), sc.getResourceId(), sc.getQuantity(), sc.getPricePerUnit(),
                sc.getWinningTownId() == null ? courierId.toString() : sc.getWinningTownId().toString(),
                destTown == null ? destTownName : destTown.getName());

        grantCourierCargo(sellerTown, sc, courierId, destTownName);

        markDirty();
        broadcastUpdate();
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

    private void closeAuctions() {
        List<Contract> contractsCopy = new ArrayList<>(contracts);

        for (Contract contract : contractsCopy) {
            if (contract instanceof SellContract sc) {
                if (sc.isExpired() && !sc.isCompleted() && sc.getWinningTownId() == null) {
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
                                sellerTown.addResource(net.minecraft.world.item.Items.EMERALD, bidEscrowed);
                                winnerTown.removeEscrowResource(net.minecraft.world.item.Items.EMERALD, bidEscrowed);
                            }

                            net.minecraft.world.item.Item item = com.quackers29.businesscraft.util.ContractItemHelper
                                    .getBaseItemForResource(sc.getResourceId());
                            if (item != null && item != net.minecraft.world.item.Items.PAPER) {
                                sellerTown.removeEscrowResource(item, sc.getQuantity());
                            }

                            // Courier reward (distance based) stays escrowed until delivery resolves it.
                            sc.setEscrowedCourierCost(courierCost);
                            sc.setCourierReward(courierCost);
                            refundLosingBidders(sc);

                            sc.extendExpiry(
                                    (long) (com.quackers29.businesscraft.config.ConfigLoader.contractCourierAcceptanceMinutes
                                            * 60000L));

                            markDirty();
                            com.quackers29.businesscraft.debug.production.ProductionEvents.contract(
                                    winnerTown, winnerTown.getName(),
                                    highestBidder.toString(),
                                    com.quackers29.businesscraft.debug.production.ProductionEvent.CONTRACT_WON,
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
                            * com.quackers29.businesscraft.config.ConfigLoader.contractSnailMailDeliveryMinutesPerMeter
                            * 60000L);

                    sc.extendExpiry(smDuration);

                    com.quackers29.businesscraft.debug.production.ProductionEvents.contract(
                            seller, seller == null ? sc.getIssuerTownName() : seller.getName(),
                            sc.getIssuerTownId() == null ? "" : sc.getIssuerTownId().toString(),
                            com.quackers29.businesscraft.debug.production.ProductionEvent.CONTRACT_COURIER_DISPATCHED,
                            sc.getId().toString(), sc.getResourceId(), sc.getQuantity(), sc.getPricePerUnit(),
                            SellContract.SNAIL_MAIL_UUID.toString(), "snail_mail");

                    DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                            "Contract {} assigned to Snail Mail (courier acceptance expired)", sc.getId());
                    markDirty();
                    broadcastUpdate();
                }
                else if (sc.isSnailMail() && sc.isExpired() && !sc.isCompleted()) {
                    // Snail mail pays no courier, so the escrowed courier fee goes back to the winner.
                    refundCourierEscrow(sc);
                    sc.complete();
                    markDirty();
                    broadcastUpdate();
                }
            }
        }
    }

    /** Returns {@code amount} emeralds from a town's escrow to its spendable balance. */
    private static void releaseEscrow(com.quackers29.businesscraft.town.Town town, long amount) {
        if (town == null || amount <= 0) {
            return;
        }
        town.removeEscrowResource(net.minecraft.world.item.Items.EMERALD, amount);
        town.addResource(net.minecraft.world.item.Items.EMERALD, amount);
    }

    /** Refunds the courier fee still escrowed by the winner (no courier earned it). */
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
        markDirty();

        if (sc.getWinningTownId() == null) {
            return;
        }

        com.quackers29.businesscraft.town.Town buyerTown = town(sc.getWinningTownId());
        com.quackers29.businesscraft.town.Town sellerTown = town(sc.getIssuerTownId());

        if (buyerTown != null) {
            net.minecraft.world.item.Item item = com.quackers29.businesscraft.util.ContractItemHelper
                    .getBaseItemForResource(sc.getResourceId());

            if (item != null && item != net.minecraft.world.item.Items.PAPER) {
                long amountRemaining = sc.getQuantity() - sc.getDeliveredAmount();

                if (amountRemaining > 0) {
                    buyerTown.addResource(item, amountRemaining);
                }
            }
        }
        com.quackers29.businesscraft.debug.production.ProductionEvents.contract(
                buyerTown, buyerTown == null ? "" : buyerTown.getName(),
                sc.getWinningTownId().toString(),
                com.quackers29.businesscraft.debug.production.ProductionEvent.CONTRACT_DELIVERED,
                sc.getId().toString(), sc.getResourceId(), sc.getQuantity(), sc.getPricePerUnit(),
                sc.getIssuerTownId() == null ? "" : sc.getIssuerTownId().toString(),
                sellerTown == null ? sc.getIssuerTownName() : sellerTown.getName());
    }

    public void addBid(UUID contractId, UUID bidder, float amount, ServerLevel level) {
        Contract contract = getContract(contractId);
        if (contract != null) {
            if (contract instanceof SellContract sc) {
                if (sc.getWinningTownId() != null && !sc.isCourierAssigned() && !sc.isExpired()) {
                    if (level == null) {
                        return;
                    }
                    handleCourierAcceptance(sc, contractId, bidder, level);
                    return;
                }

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

                long availableEmeralds = bidderTown.getResourceCount(net.minecraft.world.item.Items.EMERALD);
                if (availableEmeralds < deltaRequired) {
                    LOGGER.warn("Town {} cannot afford a bid of {} on contract {} ({} emeralds available, {} needed)",
                            bidderTown.getName(), roundedAmount, contractId, availableEmeralds, deltaRequired);
                    return;
                }

                contract.addBid(bidder, bidderTown.getName(), roundedAmount);
                sc.setBidEscrow(bidder, newEscrow);

                bidderTown.addResource(net.minecraft.world.item.Items.EMERALD, -deltaRequired);
                bidderTown.addEscrowResource(net.minecraft.world.item.Items.EMERALD, deltaRequired);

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
                broadcastUpdate();
                com.quackers29.businesscraft.debug.production.ProductionEvents.contract(
                        bidderTown, bidderTown.getName(), bidderTown.getId().toString(),
                        com.quackers29.businesscraft.debug.production.ProductionEvent.CONTRACT_BID,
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
        return (int) Math.ceil(distance / com.quackers29.businesscraft.config.ConfigLoader.contractCourierBlocksPerEmerald);
    }

    /** Players for whom {@code isViewing} holds; only they receive board updates. */
    static <P> List<P> filterViewers(java.util.Collection<P> players, java.util.function.Predicate<P> isViewing) {
        List<P> viewers = new ArrayList<>();
        for (P player : players) {
            if (isViewing.test(player)) {
                viewers.add(player);
            }
        }
        return viewers;
    }

    /** Sends the board only to players that currently have the contract board open. */
    private void broadcastUpdate() {
        try {
            if (PlatformAccess.networkMessages != null && level != null) {
                List<net.minecraft.server.level.ServerPlayer> viewers = filterViewers(
                        level.getServer().getPlayerList().getPlayers(),
                        p -> p.containerMenu instanceof com.quackers29.businesscraft.menu.ContractBoardMenu);
                if (viewers.isEmpty()) {
                    return;
                }
                Map<String, Float> prices = getAllMarketPrices();
                com.quackers29.businesscraft.network.packets.ui.ContractSyncPacket packet = new com.quackers29.businesscraft.network.packets.ui.ContractSyncPacket(
                        contracts, prices);
                for (net.minecraft.server.level.ServerPlayer viewer : viewers) {
                    PlatformAccess.getNetworkMessages().sendToPlayer(packet, viewer);
                }
            }
        } catch (Exception e) {
            LOGGER.error("Failed to broadcast contract update", e);
        }
    }
}
