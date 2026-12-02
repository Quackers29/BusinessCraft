package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.town.data.TownLeaderboardData;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.ClientPacketDispatcher;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server → Client: Send leaderboard data for all towns.
 */
public class LeaderboardDataResponsePacket implements BCPacket {
    private final List<TownLeaderboardData> towns;
    private final String currentTownName;

    public LeaderboardDataResponsePacket(List<TownLeaderboardData> towns, String currentTownName) {
        this.towns = towns;
        this.currentTownName = currentTownName != null ? currentTownName : "";
    }

    public LeaderboardDataResponsePacket(FriendlyByteBuf buf) {
        this.currentTownName = buf.readUtf();
        int size = ServerPacketGuards.readBoundedSize(buf);
        this.towns = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            UUID townId = buf.readUUID();
            String name = buf.readUtf();
            BlockPos position = buf.readBlockPos();
            long population = buf.readLong();
            long money = buf.readLong();
            float happiness = buf.readFloat();
            long tourism = buf.readLong();
            double journeyDistance = buf.readDouble();
            String notorietyLabel = buf.readUtf();
            this.towns.add(new TownLeaderboardData(
                    townId, name, position, population, money, happiness, tourism, journeyDistance, notorietyLabel));
        }
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUtf(currentTownName);
        buf.writeInt(towns.size());
        for (TownLeaderboardData town : towns) {
            buf.writeUUID(town.townId());
            buf.writeUtf(town.name());
            buf.writeBlockPos(town.position());
            buf.writeLong(town.population());
            buf.writeLong(town.money());
            buf.writeFloat(town.happiness());
            buf.writeLong(town.tourism());
            buf.writeDouble(town.journeyDistance());
            buf.writeUtf(town.notorietyLabel());
        }
    }

    public static void encode(LeaderboardDataResponsePacket msg, FriendlyByteBuf buf) {
        msg.write(buf);
    }

    public static LeaderboardDataResponsePacket decode(FriendlyByteBuf buf) {
        return new LeaderboardDataResponsePacket(buf);
    }

    public static void handle(LeaderboardDataResponsePacket packet, PacketContext context) {
        context.enqueueWork(() -> ClientPacketDispatcher.dispatch(packet));
    }

    public String getCurrentTownName() {
        return currentTownName;
    }

    public List<TownLeaderboardData> getTowns() {
        return towns;
    }
}
