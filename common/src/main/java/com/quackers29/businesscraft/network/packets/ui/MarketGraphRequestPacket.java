package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * Client-to-server request controlling a Market Graph viewer session for a town:
 * {@link Action#OPEN} starts viewing and requests the item catalog + initial series,
 * {@link Action#SELECT} requests one item's global and town history series,
 * {@link Action#CLOSE} ends the viewer session so no further live updates are pushed.
 */
public class MarketGraphRequestPacket implements BCPacket {

    public enum Action {
        OPEN,
        SELECT,
        CLOSE
    }

    private final BlockPos townPos;
    private final Action action;
    private final String resourceId;

    public MarketGraphRequestPacket(BlockPos townPos, Action action, String resourceId) {
        this.townPos = townPos != null ? townPos : BlockPos.ZERO;
        this.action = action != null ? action : Action.CLOSE;
        this.resourceId = (this.action == Action.SELECT && resourceId != null) ? resourceId : "";
    }

    public static MarketGraphRequestPacket open(BlockPos townPos) {
        return new MarketGraphRequestPacket(townPos, Action.OPEN, "");
    }

    public static MarketGraphRequestPacket select(BlockPos townPos, String resourceId) {
        return new MarketGraphRequestPacket(townPos, Action.SELECT, resourceId);
    }

    public static MarketGraphRequestPacket close(BlockPos townPos) {
        return new MarketGraphRequestPacket(townPos, Action.CLOSE, "");
    }

    public MarketGraphRequestPacket(FriendlyByteBuf buf) {
        this.townPos = buf.readBlockPos();
        this.action = buf.readEnum(Action.class);
        this.resourceId = this.action == Action.SELECT
                ? buf.readUtf(ServerPacketGuards.MAX_PACKET_STRING_LENGTH)
                : "";
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(townPos);
        buf.writeEnum(action);
        if (action == Action.SELECT) {
            buf.writeUtf(ServerPacketGuards.sanitizeBoundedText(resourceId, ServerPacketGuards.MAX_PACKET_STRING_LENGTH),
                    ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
        }
    }

    public static void encode(MarketGraphRequestPacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }

    public static MarketGraphRequestPacket decode(FriendlyByteBuf buf) {
        return new MarketGraphRequestPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = context.sender();
            if (player == null) {
                return;
            }
            MarketGraphSessionManager.handleRequest(player, this);
        });
    }

    public BlockPos getTownPos() {
        return townPos;
    }

    public Action getAction() {
        return action;
    }

    public String getResourceId() {
        return resourceId;
    }
}
