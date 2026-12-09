package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.economy.GraphCategory;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.ClientPacketDispatcher;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Server-to-client catalog sent when a player opens the graph screen: every graphable metric
 * (stats, stock, prices) with its tab, icon, name, unit, flags and current values.
 */
public class MarketGraphCatalogPacket implements BCPacket {

    public record ItemSummary(
            String resourceId,
            String itemId,
            String displayName,
            float currentGlobalPrice,
            float currentTownPrice,
            GraphCategory category,
            String unitLabel,
            boolean hasGlobal,
            boolean allowZero) {
        public ItemSummary {
            category = category != null ? category : GraphCategory.STATS;
            unitLabel = unitLabel != null ? unitLabel : "";
        }

        /** Same entry with new current values. */
        public ItemSummary withValues(float global, float town) {
            return new ItemSummary(resourceId, itemId, displayName, global, town, category, unitLabel,
                    hasGlobal, allowZero);
        }
    }

    private final BlockPos townPos;
    private final String townName;
    private final String currencyName;
    private final long currentGameTick;
    private final List<ItemSummary> items;

    public MarketGraphCatalogPacket(BlockPos townPos, String townName, String currencyName,
            long currentGameTick, List<ItemSummary> items) {
        this.townPos = townPos != null ? townPos : BlockPos.ZERO;
        this.townName = townName != null ? townName : "";
        this.currencyName = currencyName != null ? currencyName : "Emeralds";
        this.currentGameTick = currentGameTick;
        this.items = items != null ? List.copyOf(items) : List.of();
    }

    public MarketGraphCatalogPacket(FriendlyByteBuf buf) {
        this.townPos = buf.readBlockPos();
        this.townName = buf.readUtf(ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
        this.currencyName = buf.readUtf(ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
        this.currentGameTick = buf.readLong();
        int count = ServerPacketGuards.readBoundedSize(buf);
        List<ItemSummary> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String resourceId = buf.readUtf(ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
            String itemId = buf.readUtf(ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
            String displayName = buf.readUtf(ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
            float globalPrice = buf.readFloat();
            float townPrice = buf.readFloat();
            GraphCategory category = buf.readEnum(GraphCategory.class);
            String unitLabel = buf.readUtf(ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
            byte flags = buf.readByte();
            list.add(new ItemSummary(resourceId, itemId, displayName, globalPrice, townPrice, category, unitLabel,
                    (flags & 1) != 0, (flags & 2) != 0));
        }
        this.items = Collections.unmodifiableList(list);
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(townPos);
        buf.writeUtf(ServerPacketGuards.sanitizeBoundedText(townName, ServerPacketGuards.MAX_PACKET_STRING_LENGTH),
                ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
        buf.writeUtf(ServerPacketGuards.sanitizeBoundedText(currencyName, ServerPacketGuards.MAX_PACKET_STRING_LENGTH),
                ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
        buf.writeLong(currentGameTick);
        buf.writeInt(items.size());
        for (ItemSummary item : items) {
            buf.writeUtf(ServerPacketGuards.sanitizeBoundedText(item.resourceId(),
                    ServerPacketGuards.MAX_PACKET_STRING_LENGTH), ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
            buf.writeUtf(ServerPacketGuards.sanitizeBoundedText(item.itemId(),
                    ServerPacketGuards.MAX_PACKET_STRING_LENGTH), ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
            buf.writeUtf(ServerPacketGuards.sanitizeBoundedText(item.displayName(),
                    ServerPacketGuards.MAX_PACKET_STRING_LENGTH), ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
            buf.writeFloat(item.currentGlobalPrice());
            buf.writeFloat(item.currentTownPrice());
            buf.writeEnum(item.category());
            buf.writeUtf(ServerPacketGuards.sanitizeBoundedText(item.unitLabel(),
                    ServerPacketGuards.MAX_PACKET_STRING_LENGTH), ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
            buf.writeByte((item.hasGlobal() ? 1 : 0) | (item.allowZero() ? 2 : 0));
        }
    }

    public static void encode(MarketGraphCatalogPacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }

    public static MarketGraphCatalogPacket decode(FriendlyByteBuf buf) {
        return new MarketGraphCatalogPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> ClientPacketDispatcher.dispatch(this));
    }

    public BlockPos getTownPos() {
        return townPos;
    }

    public String getTownName() {
        return townName;
    }

    public String getCurrencyName() {
        return currencyName;
    }

    public long getCurrentGameTick() {
        return currentGameTick;
    }

    public List<ItemSummary> getItems() {
        return items;
    }
}
