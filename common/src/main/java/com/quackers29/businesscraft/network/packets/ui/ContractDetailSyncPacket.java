package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.contract.viewmodel.ContractDetailViewModel;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.ui.managers.TownDataCacheManager;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Server-to-client packet containing full contract details.
 * Sent in response to RequestContractDetailPacket.
 */
public class ContractDetailSyncPacket implements BCPacket {

    private final ContractDetailViewModel detail;
    private final long serverCurrentTime;

    public ContractDetailSyncPacket(ContractDetailViewModel detail, long serverCurrentTime) {
        this.detail = detail;
        this.serverCurrentTime = serverCurrentTime;
    }

    public ContractDetailSyncPacket(FriendlyByteBuf buf) {
        this.serverCurrentTime = buf.readLong();
        this.detail = new ContractDetailViewModel(buf);
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeLong(serverCurrentTime);
        detail.toBytes(buf);
    }

    public static void encode(ContractDetailSyncPacket msg, FriendlyByteBuf buf) {
        msg.write(buf);
    }

    public static ContractDetailSyncPacket decode(FriendlyByteBuf buf) {
        return new ContractDetailSyncPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            TownDataCacheManager.updateContractDetail(detail, serverCurrentTime);
        });
    }

    // Getters
    public ContractDetailViewModel getDetail() { return detail; }
    public long getServerCurrentTime() { return serverCurrentTime; }
}

