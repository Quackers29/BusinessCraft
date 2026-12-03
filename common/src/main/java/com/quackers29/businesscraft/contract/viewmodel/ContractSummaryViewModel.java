package com.quackers29.businesscraft.contract.viewmodel;

import net.minecraft.network.FriendlyByteBuf;
import java.util.UUID;

/**
 * Lightweight view-model for contract list display.
 * Contains only the data needed to render a contract summary in the list view.
 * All display strings are pre-calculated on the server.
 */
public class ContractSummaryViewModel {

    private final float highestBid;
    private final UUID contractId;
    private final String contractType;
    private final String resourceId;
    private final String iconItemId;
    private final long quantity;
    private final UUID issuerTownId;
    private final String issuerTownName;

    private final String timeRemainingDisplay;
    private final String highestBidDisplay;
    private final String statusDisplay;
    private final String priceDisplay;

    private final boolean canBid;
    private final boolean canAcceptCourier;
    private final boolean isExpired;
    private final boolean isDelivered;

    public ContractSummaryViewModel(
            UUID contractId,
            String contractType,
            String resourceId,
            String iconItemId,
            long quantity,
            UUID issuerTownId,
            String issuerTownName,
            String timeRemainingDisplay,
            String highestBidDisplay,
            String statusDisplay,
            String priceDisplay,
            float highestBid,
            boolean canBid,
            boolean canAcceptCourier,
            boolean isExpired,
            boolean isDelivered) {
        this.contractId = contractId;
        this.contractType = contractType;
        this.resourceId = resourceId;
        this.iconItemId = iconItemId;
        this.quantity = quantity;
        this.issuerTownId = issuerTownId;
        this.issuerTownName = issuerTownName;
        this.timeRemainingDisplay = timeRemainingDisplay;
        this.highestBidDisplay = highestBidDisplay;
        this.statusDisplay = statusDisplay;
        this.priceDisplay = priceDisplay;
        this.highestBid = highestBid;
        this.canBid = canBid;
        this.canAcceptCourier = canAcceptCourier;
        this.isExpired = isExpired;
        this.isDelivered = isDelivered;
    }

    public ContractSummaryViewModel(FriendlyByteBuf buf) {
        this.contractId = buf.readUUID();
        this.contractType = buf.readUtf();
        this.resourceId = buf.readUtf();
        this.iconItemId = buf.readUtf();
        this.quantity = buf.readLong();
        this.issuerTownId = buf.readUUID();
        this.issuerTownName = buf.readUtf();
        this.timeRemainingDisplay = buf.readUtf();
        this.highestBidDisplay = buf.readUtf();
        this.statusDisplay = buf.readUtf();
        this.priceDisplay = buf.readUtf();
        this.highestBid = buf.readFloat();
        this.canBid = buf.readBoolean();
        this.canAcceptCourier = buf.readBoolean();
        this.isExpired = buf.readBoolean();
        this.isDelivered = buf.readBoolean();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUUID(contractId);
        buf.writeUtf(contractType);
        buf.writeUtf(resourceId);
        buf.writeUtf(iconItemId);
        buf.writeLong(quantity);
        buf.writeUUID(issuerTownId);
        buf.writeUtf(issuerTownName);
        buf.writeUtf(timeRemainingDisplay);
        buf.writeUtf(highestBidDisplay);
        buf.writeUtf(statusDisplay);
        buf.writeUtf(priceDisplay);
        buf.writeFloat(highestBid);
        buf.writeBoolean(canBid);
        buf.writeBoolean(canAcceptCourier);
        buf.writeBoolean(isExpired);
        buf.writeBoolean(isDelivered);
    }

    public UUID getContractId() { return contractId; }
    public String getContractType() { return contractType; }
    public String getResourceId() { return resourceId; }
    /** Item the server picked to picture the resource; empty when there is none. */
    public String getIconItemId() { return iconItemId; }
    public long getQuantity() { return quantity; }
    public UUID getIssuerTownId() { return issuerTownId; }
    public String getIssuerTownName() { return issuerTownName; }
    public String getTimeRemainingDisplay() { return timeRemainingDisplay; }
    public String getHighestBidDisplay() { return highestBidDisplay; }
    public String getStatusDisplay() { return statusDisplay; }
    public String getPriceDisplay() { return priceDisplay; }
    /** The leading bid in emeralds; 0 when nobody has bid. */
    public float getHighestBid() { return highestBid; }
    public boolean canBid() { return canBid; }
    public boolean canAcceptCourier() { return canAcceptCourier; }
    public boolean isExpired() { return isExpired; }
    public boolean isDelivered() { return isDelivered; }
}
