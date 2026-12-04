package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.economy.MarketPriceHistory;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.ClientPacketDispatcher;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Server-to-client price history series for one selected market item (both global and town series).
 * Uses delta-varlong encoding for timestamps and exact IEEE-754 floats for prices, bounded by
 * {@link MarketPriceHistory#CAPACITY}.
 * <p>
 * When {@link #isAppend()} is {@code false}, the series replaces the client's cached buffer for this item.
 * When {@link #isAppend()} is {@code true}, the samples are appended as live updates while the screen stays open.
 */
public class MarketGraphSeriesPacket implements BCPacket {

    private final BlockPos townPos;
    private final String resourceId;
    private final long currentGameTick;
    private final boolean append;
    private final float currentGlobalPrice;
    private final float currentTownPrice;
    private final long[] globalTicks;
    private final float[] globalPrices;
    private final long[] townTicks;
    private final float[] townPrices;

    public MarketGraphSeriesPacket(BlockPos townPos, String resourceId, long currentGameTick, boolean append,
            float currentGlobalPrice, float currentTownPrice,
            long[] globalTicks, float[] globalPrices,
            long[] townTicks, float[] townPrices) {
        this.townPos = townPos != null ? townPos : BlockPos.ZERO;
        this.resourceId = resourceId != null ? resourceId : "";
        this.currentGameTick = currentGameTick;
        this.append = append;
        this.currentGlobalPrice = currentGlobalPrice;
        this.currentTownPrice = currentTownPrice;
        int gLen = boundedLength(globalTicks, globalPrices);
        this.globalTicks = copyTail(globalTicks, gLen);
        this.globalPrices = copyTail(globalPrices, gLen);
        int tLen = boundedLength(townTicks, townPrices);
        this.townTicks = copyTail(townTicks, tLen);
        this.townPrices = copyTail(townPrices, tLen);
    }

    public MarketGraphSeriesPacket(FriendlyByteBuf buf) {
        this.townPos = buf.readBlockPos();
        this.resourceId = buf.readUtf(ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
        this.currentGameTick = buf.readLong();
        this.append = buf.readBoolean();
        this.currentGlobalPrice = buf.readFloat();
        this.currentTownPrice = buf.readFloat();

        int gLen = readSeriesLength(buf);
        this.globalTicks = readDeltaTicks(buf, gLen);
        this.globalPrices = readFloats(buf, gLen);

        int tLen = readSeriesLength(buf);
        this.townTicks = readDeltaTicks(buf, tLen);
        this.townPrices = readFloats(buf, tLen);
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(townPos);
        buf.writeUtf(ServerPacketGuards.sanitizeBoundedText(resourceId, ServerPacketGuards.MAX_PACKET_STRING_LENGTH),
                ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
        buf.writeLong(currentGameTick);
        buf.writeBoolean(append);
        buf.writeFloat(currentGlobalPrice);
        buf.writeFloat(currentTownPrice);

        writeSeries(buf, globalTicks, globalPrices);
        writeSeries(buf, townTicks, townPrices);
    }

    public static void encode(MarketGraphSeriesPacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }

    public static MarketGraphSeriesPacket decode(FriendlyByteBuf buf) {
        return new MarketGraphSeriesPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> ClientPacketDispatcher.dispatch(this));
    }

    private static void writeSeries(FriendlyByteBuf buf, long[] ticks, float[] prices) {
        int len = ticks.length;
        buf.writeVarInt(len);
        if (len > 0) {
            buf.writeVarLong(ticks[0]);
            for (int i = 1; i < len; i++) {
                buf.writeVarLong(ticks[i] - ticks[i - 1]);
            }
            for (int i = 0; i < len; i++) {
                buf.writeFloat(prices[i]);
            }
        }
    }

    private static int readSeriesLength(FriendlyByteBuf buf) {
        int len = buf.readVarInt();
        if (len < 0 || len > MarketPriceHistory.CAPACITY) {
            throw new IllegalArgumentException(
                    "Market graph series length " + len + " out of bounds [0, " + MarketPriceHistory.CAPACITY + "]");
        }
        // Each sample requires at least 4 bytes for the float + 1 byte for its tick varlong
        if ((long) len * 5L > buf.readableBytes()) {
            throw new IllegalArgumentException(
                    "Market graph series length " + len + " exceeds readable bytes " + buf.readableBytes());
        }
        return len;
    }

    private static long[] readDeltaTicks(FriendlyByteBuf buf, int len) {
        long[] ticks = new long[len];
        if (len > 0) {
            ticks[0] = buf.readVarLong();
            for (int i = 1; i < len; i++) {
                ticks[i] = ticks[i - 1] + buf.readVarLong();
            }
        }
        return ticks;
    }

    private static float[] readFloats(FriendlyByteBuf buf, int len) {
        float[] prices = new float[len];
        for (int i = 0; i < len; i++) {
            prices[i] = buf.readFloat();
        }
        return prices;
    }

    private static int boundedLength(long[] ticks, float[] prices) {
        if (ticks == null || prices == null) {
            return 0;
        }
        return Math.min(Math.min(ticks.length, prices.length), MarketPriceHistory.CAPACITY);
    }

    private static long[] copyTail(long[] src, int len) {
        if (len <= 0) {
            return new long[0];
        }
        long[] out = new long[len];
        System.arraycopy(src, src.length - len, out, 0, len);
        return out;
    }

    private static float[] copyTail(float[] src, int len) {
        if (len <= 0) {
            return new float[0];
        }
        float[] out = new float[len];
        System.arraycopy(src, src.length - len, out, 0, len);
        return out;
    }

    public BlockPos getTownPos() {
        return townPos;
    }

    public String getResourceId() {
        return resourceId;
    }

    public long getCurrentGameTick() {
        return currentGameTick;
    }

    public boolean isAppend() {
        return append;
    }

    public float getCurrentGlobalPrice() {
        return currentGlobalPrice;
    }

    public float getCurrentTownPrice() {
        return currentTownPrice;
    }

    public long[] getGlobalTicks() {
        return globalTicks.clone();
    }

    public float[] getGlobalPrices() {
        return globalPrices.clone();
    }

    public long[] getTownTicks() {
        return townTicks.clone();
    }

    public float[] getTownPrices() {
        return townPrices.clone();
    }
}
