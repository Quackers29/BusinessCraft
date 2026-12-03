package com.quackers29.businesscraft.network.packets.ui;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.Town;

import java.util.UUID;

/**
 * Packet sent from client to server to request detailed platform data for a
 * specific town.
 * This is sent when the user clicks on a town in the map view.
 */
public class RequestTownPlatformDataPacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(RequestTownPlatformDataPacket.class);

    private final UUID townId;

    public RequestTownPlatformDataPacket(UUID townId) {
        this.townId = townId;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(townId);
    }

    public static RequestTownPlatformDataPacket decode(FriendlyByteBuf buf) {
        UUID townId = buf.readUUID();
        return new RequestTownPlatformDataPacket(townId);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            try {
                ServerPlayer player = context.sender();
                if (player == null) {
                    DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                            "Received RequestTownPlatformDataPacket with null sender");
                    return;
                }

                ServerLevel level = player.serverLevel();
                TownManager townManager = TownManager.get(level);
                Town town = townManager.getTown(townId);

                if (town == null) {
                    DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                            "Town not found for platform data request: {}", townId);
                    return;
                }

                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "Processing platform data request for town: {} ({})", town.getName(), townId);

                // Served from the town, so an unloaded town answers too and no chunk is loaded
                TownPlatformDataResponsePacket response = TownPlatformDataResponsePacket.of(town);
                PlatformAccess.getNetworkMessages().sendToPlayer(response, player);

                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "Sent platform data response for town {} with {} platforms",
                        town.getName(), response.getPlatforms().size());

            } catch (Exception e) {
                LOGGER.error("Error handling RequestTownPlatformDataPacket", e);
            }
        });
    }

    public UUID getTownId() { return townId; }
}
