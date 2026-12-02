package com.quackers29.businesscraft.network.packets.debug;

import net.minecraft.network.FriendlyByteBuf;
import com.quackers29.businesscraft.client.TownDebugOverlay;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;

import java.util.ArrayList;
import java.util.List;

/**
 * Response packet for town debug data (server -> client)
 */
public class TownDataResponsePacket implements BCPacket {
    private final List<TownDebugOverlay.TownDebugData> townData;

    public TownDataResponsePacket(List<TownDebugOverlay.TownDebugData> townData) {
        this.townData = townData != null ? new ArrayList<>(townData) : new ArrayList<>();
    }

    public TownDataResponsePacket(FriendlyByteBuf buf) {
        int size = ServerPacketGuards.readBoundedSize(buf);
        townData = new ArrayList<>(size);

        for (int i = 0; i < size; i++) {
            String id = buf.readUtf();
            String name = buf.readUtf();
            String position = buf.readUtf();
            int population = buf.readInt();

            boolean touristSpawningEnabled = buf.readBoolean();
            boolean canSpawnTourists = buf.readBoolean();
            String pathStart = buf.readBoolean() ? buf.readUtf() : null;
            String pathEnd = buf.readBoolean() ? buf.readUtf() : null;
            int totalVisitors = buf.readInt();

            townData.add(new TownDebugOverlay.TownDebugData(
                    id, name, position, population,
                    touristSpawningEnabled, canSpawnTourists,
                    pathStart, pathEnd, totalVisitors));
        }
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(townData.size());

        for (TownDebugOverlay.TownDebugData data : townData) {
            buf.writeUtf(data.id);
            buf.writeUtf(data.name);
            buf.writeUtf(data.position);
            buf.writeInt(data.population);

            buf.writeBoolean(data.touristSpawningEnabled);
            buf.writeBoolean(data.canSpawnTourists);
            buf.writeBoolean(data.pathStart != null);
            if (data.pathStart != null)
                buf.writeUtf(data.pathStart);
            buf.writeBoolean(data.pathEnd != null);
            if (data.pathEnd != null)
                buf.writeUtf(data.pathEnd);
            buf.writeInt(data.totalVisitors);
        }
    }

    public static TownDataResponsePacket decode(FriendlyByteBuf buf) {
        return new TownDataResponsePacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            // Update the overlay with the received data
            TownDebugOverlay.setTownData(townData);
            // No notification message - silently update the data
        });
    }

    public List<TownDebugOverlay.TownDebugData> getTownData() {
        return townData;
    }
}
