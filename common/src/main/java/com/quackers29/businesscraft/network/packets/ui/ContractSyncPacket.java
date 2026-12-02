package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.contract.Contract;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.menu.ContractBoardMenu;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Packet to sync active contracts from server to client.
 */
public class ContractSyncPacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(ContractSyncPacket.class);

    private final List<Contract> contracts;
    private final java.util.Map<String, Float> marketPrices;

    public ContractSyncPacket(List<Contract> contracts, java.util.Map<String, Float> marketPrices) {
        this.contracts = contracts;
        this.marketPrices = marketPrices;
    }

    public ContractSyncPacket(FriendlyByteBuf buf) {
        int size = ServerPacketGuards.readBoundedSize(buf);
        this.contracts = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            String type = buf.readUtf();
            CompoundTag tag = buf.readNbt();
            Contract contract = null;

            if ("sell".equals(type) && tag != null) {
                contract = new SellContract(tag);
            }

            if (contract != null) {
                this.contracts.add(contract);
            }
        }

        int mapSize = ServerPacketGuards.readBoundedSize(buf);
        this.marketPrices = new java.util.HashMap<>(mapSize);
        for (int i = 0; i < mapSize; i++) {
            this.marketPrices.put(buf.readUtf(), buf.readFloat());
        }
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeInt(contracts.size());
        for (Contract c : contracts) {
            buf.writeUtf(c.getType());
            CompoundTag tag = new CompoundTag();
            c.save(tag);
            buf.writeNbt(tag);
        }

        buf.writeInt(marketPrices.size());
        marketPrices.forEach((k, v) -> {
            buf.writeUtf(k);
            buf.writeFloat(v);
        });
    }

    // Static methods for Forge network registration
    public static void encode(ContractSyncPacket msg, FriendlyByteBuf buf) {
        msg.write(buf);
    }

    public static ContractSyncPacket decode(FriendlyByteBuf buf) {
        return new ContractSyncPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            Player player = (Player) PlatformAccess.getClient().getPlayer();
            if (player != null && player.containerMenu instanceof ContractBoardMenu menu) {
                menu.setContracts(contracts);
            }
            com.quackers29.businesscraft.client.ClientGlobalMarket.get().setPrices(marketPrices);
        });
    }

    public List<Contract> getContracts() { return contracts; }
    public java.util.Map<String, Float> getMarketPrices() { return marketPrices; }
}

