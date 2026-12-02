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

    public ContractSyncPacket(List<Contract> contracts) {
        this.contracts = contracts;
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
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeInt(contracts.size());
        for (Contract c : contracts) {
            buf.writeUtf(c.getType());
            CompoundTag tag = new CompoundTag();
            c.save(tag);
            buf.writeNbt(tag);
        }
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
        });
    }

    public List<Contract> getContracts() { return contracts; }
}

