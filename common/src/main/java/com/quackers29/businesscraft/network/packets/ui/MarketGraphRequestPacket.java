package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.economy.GraphCategory;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * Client-to-server request controlling a graph viewer session for a town:
 * {@link Action#OPEN} starts viewing and requests the catalog plus the opening tab's first series,
 * {@link Action#SELECT} requests one metric's series,
 * {@link Action#CLOSE} ends the session so no further live updates are pushed.
 * OPEN and SELECT carry the visible window in ticks, so only that span of history is sent.
 */
public class MarketGraphRequestPacket implements BCPacket {

    public enum Action {
        OPEN,
        SELECT,
        CLOSE
    }

    /** Window meaning "all history". */
    public static final long ALL_HISTORY = Long.MAX_VALUE;

    private final BlockPos townPos;
    private final Action action;
    private final String resourceId;
    private final GraphCategory initialCategory;
    private final long windowTicks;

    public MarketGraphRequestPacket(BlockPos townPos, Action action, String resourceId,
            GraphCategory initialCategory, long windowTicks) {
        this.townPos = townPos != null ? townPos : BlockPos.ZERO;
        this.action = action != null ? action : Action.CLOSE;
        this.resourceId = (this.action == Action.SELECT && resourceId != null) ? resourceId : "";
        this.initialCategory = initialCategory != null ? initialCategory : GraphCategory.STATS;
        this.windowTicks = windowTicks > 0L ? windowTicks : ALL_HISTORY;
    }

    public static MarketGraphRequestPacket open(BlockPos townPos, GraphCategory initialCategory, long windowTicks) {
        return new MarketGraphRequestPacket(townPos, Action.OPEN, "", initialCategory, windowTicks);
    }

    public static MarketGraphRequestPacket select(BlockPos townPos, String metricId, long windowTicks) {
        return new MarketGraphRequestPacket(townPos, Action.SELECT, metricId, null, windowTicks);
    }

    public static MarketGraphRequestPacket close(BlockPos townPos) {
        return new MarketGraphRequestPacket(townPos, Action.CLOSE, "", null, ALL_HISTORY);
    }

    public MarketGraphRequestPacket(FriendlyByteBuf buf) {
        this.townPos = buf.readBlockPos();
        this.action = buf.readEnum(Action.class);
        this.resourceId = this.action == Action.SELECT
                ? buf.readUtf(ServerPacketGuards.MAX_PACKET_STRING_LENGTH)
                : "";
        this.initialCategory = this.action == Action.OPEN ? buf.readEnum(GraphCategory.class) : GraphCategory.STATS;
        long window = this.action == Action.CLOSE ? ALL_HISTORY : buf.readLong();
        this.windowTicks = window > 0L ? window : ALL_HISTORY;
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(townPos);
        buf.writeEnum(action);
        if (action == Action.SELECT) {
            buf.writeUtf(ServerPacketGuards.sanitizeBoundedText(resourceId, ServerPacketGuards.MAX_PACKET_STRING_LENGTH),
                    ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
        }
        if (action == Action.OPEN) {
            buf.writeEnum(initialCategory);
        }
        if (action != Action.CLOSE) {
            buf.writeLong(windowTicks);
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

    public GraphCategory getInitialCategory() {
        return initialCategory;
    }

    public long getWindowTicks() {
        return windowTicks;
    }
}
