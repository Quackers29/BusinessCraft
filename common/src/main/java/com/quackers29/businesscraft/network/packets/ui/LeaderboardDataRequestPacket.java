package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.economy.Currency;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.economy.JourneyProgress;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.data.TownLeaderboardData;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client → Server: Request leaderboard data for all towns.
 */
public class LeaderboardDataRequestPacket implements BCPacket {
    private final String currentTownName;

    public LeaderboardDataRequestPacket(String currentTownName) {
        this.currentTownName = currentTownName != null ? currentTownName : "";
    }

    public LeaderboardDataRequestPacket(FriendlyByteBuf buf) {
        this.currentTownName = buf.readUtf(ServerPacketGuards.maxTownNameLength());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUtf(ServerPacketGuards.sanitizeBoundedText(currentTownName, ServerPacketGuards.maxTownNameLength()),
                ServerPacketGuards.maxTownNameLength());
    }

    public static void encode(LeaderboardDataRequestPacket msg, FriendlyByteBuf buf) {
        msg.write(buf);
    }

    public static LeaderboardDataRequestPacket decode(FriendlyByteBuf buf) {
        return new LeaderboardDataRequestPacket(buf);
    }

    public String getCurrentTownName() {
        return currentTownName;
    }

    public static void handle(LeaderboardDataRequestPacket packet, PacketContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = context.sender();
            if (player == null) return;

            // Get all towns from the server
            TownManager townManager = TownManager.get(player.serverLevel());
            Map<UUID, Town> allTowns = townManager.getAllTowns();

            // Convert to leaderboard data
            List<TownLeaderboardData> leaderboardData = new ArrayList<>();
            for (Town town : allTowns.values()) {
                double journey = town.getTotalTouristDistance();
                TownLeaderboardData data = new TownLeaderboardData(
                    town.getId(),
                    town.getName(),
                    town.getPosition(),
                    town.getPopulation(),
                    town.getResourceCount(Currency.ledgerId()),
                    town.getHappiness(),
                    town.getTotalTouristsArrived(),
                    journey,
                    JourneyProgress.formatTownNotoriety(journey, EconomyConfig.get().notorietyDistances)
                );
                leaderboardData.add(data);
            }

            // Send response back to client
            String safeTownName = ServerPacketGuards.sanitizeBoundedText(
                    packet.getCurrentTownName(), ServerPacketGuards.maxTownNameLength());
            LeaderboardDataResponsePacket responsePacket = new LeaderboardDataResponsePacket(
                leaderboardData,
                safeTownName
            );
            PlatformAccess.getNetworkMessages().sendToPlayer(responsePacket, player);
        });
    }
}
