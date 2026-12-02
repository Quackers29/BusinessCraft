package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.config.ConfigLoader;
import net.minecraft.nbt.CompoundTag;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SellContract extends Contract {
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

    // No initializer: the tag constructor runs load() from the super constructor, before field initializers.
    private Map<UUID, BidEscrow> bidEscrows;
    /** Courier cost still held in the winner's escrow after the auction closed. */
    private int escrowedCourierCost;

    public static final UUID SNAIL_MAIL_UUID = UUID.fromString("00000000-0000-0000-0000-000000000000");

    public boolean isSnailMail() {
        return SNAIL_MAIL_UUID.equals(courierId);
    }

    private static long clampQuantity(long quantity) {
        return Math.max(1L, Math.min(ConfigLoader.contractMaxQuantity, quantity));
    }

    private static float clampUnitPrice(float price) {
        return Math.max((float) ConfigLoader.contractMinUnitPrice,
                Math.min((float) ConfigLoader.contractMaxUnitPrice, price));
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
        this.bidEscrows = new HashMap<>();
    }

    public SellContract(CompoundTag tag) {
        super(tag);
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
    protected void saveAdditional(CompoundTag tag) {
        tag.putString("resourceId", resourceId);
        tag.putLong("quantity", quantity);
        tag.putFloat("pricePerUnit", pricePerUnit);
        if (buyerTownId != null) {
            tag.putUUID("buyerTownId", buyerTownId);
        }
        if (winningTownId != null) {
            tag.putUUID("winningTownId", winningTownId);
        }
        if (winningTownName != null) {
            tag.putString("winningTownName", winningTownName);
        }
        tag.putFloat("acceptedBid", acceptedBid);
        tag.putBoolean("isDelivered", isDelivered);

        if (courierId != null) {
            tag.putUUID("courierId", courierId);
        }
        tag.putFloat("courierReward", courierReward);
        tag.putLong("courierAcceptedTime", courierAcceptedTime);
        tag.putLong("deliveredAmount", deliveredAmount);

        net.minecraft.nbt.ListTag escrowList = new net.minecraft.nbt.ListTag();
        for (Map.Entry<UUID, BidEscrow> entry : bidEscrows.entrySet()) {
            CompoundTag escrowTag = new CompoundTag();
            escrowTag.putUUID("bidder", entry.getKey());
            escrowTag.putInt("bid", entry.getValue().bid());
            escrowTag.putInt("courierCost", entry.getValue().courierCost());
            escrowList.add(escrowTag);
        }
        tag.put("bidEscrows", escrowList);
        tag.putInt("escrowedCourierCost", escrowedCourierCost);
    }

    @Override
    protected void loadAdditional(CompoundTag tag) {
        resourceId = tag.getString("resourceId");
        long loadedQty = tag.getLong("quantity");
        this.quantity = clampQuantity(loadedQty); // Sanitize loaded quantity
        float loadedPrice = tag.getFloat("pricePerUnit");
        this.pricePerUnit = clampUnitPrice(loadedPrice);
        if (tag.hasUUID("buyerTownId")) {
            buyerTownId = tag.getUUID("buyerTownId");
        }
        if (tag.hasUUID("winningTownId")) {
            winningTownId = tag.getUUID("winningTownId");
        }
        if (tag.contains("winningTownName")) {
            winningTownName = tag.getString("winningTownName");
        }
        acceptedBid = tag.getFloat("acceptedBid");
        isDelivered = tag.getBoolean("isDelivered");

        if (tag.hasUUID("courierId")) {
            courierId = tag.getUUID("courierId");
        }
        if (tag.contains("courierReward")) {
            courierReward = tag.getFloat("courierReward");
        }
        if (tag.contains("courierAcceptedTime")) {
            courierAcceptedTime = tag.getLong("courierAcceptedTime");
        }
        if (tag.contains("deliveredAmount")) {
            deliveredAmount = tag.getLong("deliveredAmount");
        }

        bidEscrows = new HashMap<>();
        net.minecraft.nbt.ListTag escrowList = tag.getList("bidEscrows", 10);
        for (int i = 0; i < escrowList.size(); i++) {
            CompoundTag escrowTag = escrowList.getCompound(i);
            if (escrowTag.hasUUID("bidder")) {
                bidEscrows.put(escrowTag.getUUID("bidder"),
                        new BidEscrow(escrowTag.getInt("bid"), escrowTag.getInt("courierCost")));
            }
        }
        escrowedCourierCost = Math.max(0, tag.getInt("escrowedCourierCost"));
    }

    @Override
    public String getType() {
        return "sell";
    }
}
