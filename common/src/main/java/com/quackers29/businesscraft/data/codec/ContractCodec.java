package com.quackers29.businesscraft.data.codec;

import com.quackers29.businesscraft.contract.Contract;
import com.quackers29.businesscraft.contract.SellContract;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.Map;
import java.util.UUID;

/** NBT form of contracts. Each tag names its concrete type under {@code type}. */
public final class ContractCodec {
    private static final String TYPE_SELL = "sell";

    private ContractCodec() {
    }

    public static CompoundTag write(Contract contract) {
        CompoundTag tag = new CompoundTag();
        tag.putString("type", contract.getType());
        tag.putUUID("id", contract.getId());
        tag.putUUID("issuerTownId", contract.getIssuerTownId());
        if (contract.getIssuerTownName() != null) {
            tag.putString("issuerTownName", contract.getIssuerTownName());
        }
        tag.putLong("creationTime", contract.getCreationTime());
        tag.putLong("expiryTime", contract.getExpiryTime());
        tag.putBoolean("isCompleted", contract.isCompleted());

        ListTag bids = new ListTag();
        for (Map.Entry<UUID, Float> entry : contract.getBids().entrySet()) {
            CompoundTag bidTag = new CompoundTag();
            bidTag.putUUID("bidder", entry.getKey());
            bidTag.putFloat("amount", entry.getValue());
            String name = contract.findBidderName(entry.getKey());
            if (name != null) {
                bidTag.putString("name", name);
            }
            bids.add(bidTag);
        }
        tag.put("bids", bids);

        if (contract instanceof SellContract sell) {
            writeSell(sell, tag);
        }
        return tag;
    }

    /** @return the contract, or null when the tag's type is unknown */
    public static Contract read(CompoundTag tag) {
        return TYPE_SELL.equals(tag.getString("type")) ? readSell(tag) : null;
    }

    private static void writeSell(SellContract sell, CompoundTag tag) {
        tag.putString("resourceId", sell.getResourceId());
        tag.putLong("quantity", sell.getQuantity());
        tag.putFloat("pricePerUnit", sell.getPricePerUnit());
        if (sell.getBuyerTownId() != null) {
            tag.putUUID("buyerTownId", sell.getBuyerTownId());
        }
        if (sell.getWinningTownId() != null) {
            tag.putUUID("winningTownId", sell.getWinningTownId());
        }
        if (sell.getWinningTownName() != null) {
            tag.putString("winningTownName", sell.getWinningTownName());
        }
        tag.putFloat("acceptedBid", sell.getAcceptedBid());
        tag.putBoolean("isDelivered", sell.isDelivered());
        if (sell.getCourierId() != null) {
            tag.putUUID("courierId", sell.getCourierId());
        }
        tag.putFloat("courierReward", sell.getCourierReward());
        tag.putLong("courierAcceptedTime", sell.getCourierAcceptedTime());
        tag.putLong("deliveredAmount", sell.getDeliveredAmount());

        ListTag escrows = new ListTag();
        for (Map.Entry<UUID, SellContract.BidEscrow> entry : sell.getBidEscrows().entrySet()) {
            CompoundTag escrowTag = new CompoundTag();
            escrowTag.putUUID("bidder", entry.getKey());
            escrowTag.putInt("bid", entry.getValue().bid());
            escrowTag.putInt("courierCost", entry.getValue().courierCost());
            escrows.add(escrowTag);
        }
        tag.put("bidEscrows", escrows);
        tag.putInt("escrowedCourierCost", sell.getEscrowedCourierCost());
    }

    private static SellContract readSell(CompoundTag tag) {
        SellContract sell = new SellContract(
                tag.getUUID("id"),
                tag.getUUID("issuerTownId"),
                tag.contains("issuerTownName") ? tag.getString("issuerTownName") : "Unknown Town",
                tag.getLong("creationTime"),
                tag.getLong("expiryTime"),
                tag.getBoolean("isCompleted"),
                tag.getString("resourceId"),
                tag.getLong("quantity"),
                tag.getFloat("pricePerUnit"));

        ListTag bids = tag.getList("bids", Tag.TAG_COMPOUND);
        for (int i = 0; i < bids.size(); i++) {
            CompoundTag bidTag = bids.getCompound(i);
            sell.addBid(bidTag.getUUID("bidder"), bidTag.contains("name") ? bidTag.getString("name") : null,
                    bidTag.getFloat("amount"));
        }

        if (tag.hasUUID("buyerTownId")) {
            sell.setBuyerTownId(tag.getUUID("buyerTownId"));
        }
        sell.setWinningTown(tag.hasUUID("winningTownId") ? tag.getUUID("winningTownId") : null,
                tag.contains("winningTownName") ? tag.getString("winningTownName") : null);
        sell.setAcceptedBid(tag.getFloat("acceptedBid"));
        sell.setDelivered(tag.getBoolean("isDelivered"));
        if (tag.hasUUID("courierId")) {
            sell.setCourierId(tag.getUUID("courierId"));
        }
        sell.setCourierReward(tag.getFloat("courierReward"));
        sell.setCourierAcceptedTime(tag.getLong("courierAcceptedTime"));
        sell.setDeliveredAmount(tag.getLong("deliveredAmount"));

        ListTag escrows = tag.getList("bidEscrows", Tag.TAG_COMPOUND);
        for (int i = 0; i < escrows.size(); i++) {
            CompoundTag escrowTag = escrows.getCompound(i);
            if (escrowTag.hasUUID("bidder")) {
                sell.setBidEscrow(escrowTag.getUUID("bidder"),
                        new SellContract.BidEscrow(escrowTag.getInt("bid"), escrowTag.getInt("courierCost")));
            }
        }
        sell.setEscrowedCourierCost(tag.getInt("escrowedCourierCost"));
        return sell;
    }
}
