package com.quackers29.businesscraft.contract;


import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SellContract extends Contract {
    public static final long MAX_QUANTITY = 10_000_000L;
    public static final float MIN_UNIT_PRICE = 0.01f;
    public static final float MAX_UNIT_PRICE = 1_000_000.0f;

    private String resourceId;
    private long quantity;
    private float pricePerUnit;
    private UUID buyerTownId;
    private UUID winningTownId;
    private String winningTownName;
    private float acceptedBid;
    private boolean isDelivered;

    private UUID courierId;
    private float courierReward;
    private long courierAcceptedTime;
    private long deliveredAmount;

    /** Emeralds a bidder has locked in escrow: the bid itself plus the courier cost. */
    public record BidEscrow(int bid, int courierCost) {
        public long total() {
            return (long) bid + courierCost;
        }
    }

    private final Map<UUID, BidEscrow> bidEscrows = new HashMap<>();
    /** Courier cost still held in the winner's escrow after the auction closed. */
    private int escrowedCourierCost;

    public static final UUID SNAIL_MAIL_UUID = UUID.fromString("00000000-0000-0000-0000-000000000000");

    public boolean isSnailMail() {
        return SNAIL_MAIL_UUID.equals(courierId);
    }

    private static long clampQuantity(long quantity) {
        return Math.max(1L, Math.min(MAX_QUANTITY, quantity));
    }

    private static float clampUnitPrice(float price) {
        return Math.max(MIN_UNIT_PRICE,
                Math.min(MAX_UNIT_PRICE, price));
    }

    public SellContract(UUID issuerTownId, String issuerTownName, long duration, String resourceId, long quantity,
            float pricePerUnit) {
        super(issuerTownId, issuerTownName, duration);
        this.resourceId = resourceId;
        this.quantity = clampQuantity(quantity);
        this.pricePerUnit = clampUnitPrice(pricePerUnit);

        this.buyerTownId = null;
        this.winningTownId = null;
        this.winningTownName = null;
        this.acceptedBid = 0f;
        this.isDelivered = false;

        this.courierId = null;
        this.courierReward = 0f;
        this.courierAcceptedTime = 0L;
        this.deliveredAmount = 0;
    }

    /** Rebuilds a stored contract; quantity and price are clamped to the current limits. */
    public SellContract(UUID id, UUID issuerTownId, String issuerTownName, long creationTime, long expiryTime,
            boolean completed, String resourceId, long quantity, float pricePerUnit) {
        super(id, issuerTownId, issuerTownName, creationTime, expiryTime, completed);
        this.resourceId = resourceId;
        this.quantity = clampQuantity(quantity);
        this.pricePerUnit = clampUnitPrice(pricePerUnit);
    }

    public String getResourceId() {
        return resourceId;
    }

    public long getQuantity() {
        return quantity;
    }

    public float getPricePerUnit() {
        return pricePerUnit;
    }

    public UUID getBuyerTownId() {
        return buyerTownId;
    }

    public void setBuyerTownId(UUID buyerTownId) {
        this.buyerTownId = buyerTownId;
    }

    public UUID getWinningTownId() {
        return winningTownId;
    }

    public String getWinningTownName() {
        return winningTownName;
    }

    public void setWinningTownId(UUID winningTownId) {
        this.winningTownId = winningTownId;
        this.winningTownName = null; // Clear cached name when setting new ID
    }

    public void setWinningTown(UUID winningTownId, String winningTownName) {
        this.winningTownId = winningTownId;
        this.winningTownName = winningTownName;
    }

    public float getAcceptedBid() {
        return acceptedBid;
    }

    public void setAcceptedBid(float acceptedBid) {
        this.acceptedBid = acceptedBid;
    }

    public boolean isAuctionClosed() {
        return winningTownId != null;
    }

    public boolean isDelivered() {
        return isDelivered;
    }

    public void setDelivered(boolean delivered) {
        this.isDelivered = delivered;
    }

    public UUID getCourierId() {
        return courierId;
    }

    public void setCourierId(UUID courierId) {
        this.courierId = courierId;
    }

    public float getCourierReward() {
        return courierReward;
    }

    public void setCourierReward(float courierReward) {
        this.courierReward = courierReward;
    }

    public long getCourierAcceptedTime() {
        return courierAcceptedTime;
    }

    public void setCourierAcceptedTime(long courierAcceptedTime) {
        this.courierAcceptedTime = courierAcceptedTime;
    }

    public long getDeliveredAmount() {
        return deliveredAmount;
    }

    public void setDeliveredAmount(long deliveredAmount) {
        this.deliveredAmount = deliveredAmount;
    }

    public void addDeliveredAmount(long amount) {
        this.deliveredAmount += amount;
    }

    public BidEscrow getBidEscrow(UUID bidder) {
        return bidEscrows.get(bidder);
    }

    public void setBidEscrow(UUID bidder, BidEscrow escrow) {
        bidEscrows.put(bidder, escrow);
    }

    public BidEscrow removeBidEscrow(UUID bidder) {
        return bidEscrows.remove(bidder);
    }

    public Map<UUID, BidEscrow> getBidEscrows() {
        return java.util.Collections.unmodifiableMap(bidEscrows);
    }

    public int getEscrowedCourierCost() {
        return escrowedCourierCost;
    }

    public void setEscrowedCourierCost(int escrowedCourierCost) {
        this.escrowedCourierCost = Math.max(0, escrowedCourierCost);
    }

    public boolean isCourierAssigned() {
        return courierId != null;
    }

    public boolean isDeliveryComplete() {
        return deliveredAmount >= quantity;
    }

    public int getAmount() {
        return (int) quantity;
    }

    public float getCurrentBid() {
        return pricePerUnit * quantity;
    }

    @Override
    public String getType() {
        return "sell";
    }
}
