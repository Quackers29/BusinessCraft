package com.quackers29.businesscraft.network.packets.ui;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.quackers29.businesscraft.api.PlatformAccess;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.block.entity.PlatformInterfaceEntity;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.platform.PlatformPathSync;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.network.packets.misc.BaseBlockEntityPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.quackers29.businesscraft.debug.DebugConfig;

/**
 * Packet sent when a player exits a Town UI
 * Used to show platform paths and boundaries after leaving a Town or Platform Interface
 */
public class PlayerExitUIPacket extends BaseBlockEntityPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(PlayerExitUIPacket.class);

    public PlayerExitUIPacket(BlockPos pos) {
        super(pos);
    }

    public PlayerExitUIPacket(FriendlyByteBuf buf) {
        super(buf);
    }

    private void write(FriendlyByteBuf buf) {
        super.toBytes(buf);
    }

    public static void encode(PlayerExitUIPacket msg, FriendlyByteBuf buf) {
        msg.write(buf);
    }

    public static PlayerExitUIPacket decode(FriendlyByteBuf buf) {
        return new PlayerExitUIPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = context.sender();
            if (player == null)
                return;

            Level level = player.level();
            if (level == null || pos == null)
                return;

            // Require loaded chunk and configured interaction reach
            if (!level.hasChunkAt(pos) || !ServerPacketGuards.withinReach(player, pos)) {
                LOGGER.debug("Rejected PlayerExitUIPacket from {}: unloaded or out of reach at {}",
                        player.getName().getString(), pos);
                return;
            }

            // First try to handle as a TownInterfaceEntity (original behavior)
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof TownInterfaceEntity townInterface) {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "Player {} exited TownInterfaceEntity UI at {}", player.getUUID(), pos);
                PlatformAccess.getNetworkMessages().sendToPlayer(new PlatformVisualizationPacket(pos), player);
                sendPlatformData(player, level, townInterface);
            } else if (be instanceof PlatformInterfaceEntity platformInterface) {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "Player {} exited Platform Interface UI at {}", player.getUUID(), pos);
                BlockPos townPos = platformInterface.getTownCentre();
                if (townPos != null && level.hasChunkAt(townPos)
                        && level.getBlockEntity(townPos) instanceof TownInterfaceEntity townInterface) {
                    sendPlatformData(player, level, townInterface);
                    Platform platform = townInterface.getPlatform(platformInterface.getPlatformId());
                    PlatformPathSync.show(player, townInterface, platform);
                }
            }
        });
    }

    private static void sendPlatformData(ServerPlayer player, Level level, TownInterfaceEntity townInterface) {
        java.util.UUID townId = townInterface.getTownId();
        if (townId == null || !(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        com.quackers29.businesscraft.town.Town town = com.quackers29.businesscraft.town.TownManager
                .get(serverLevel).getTown(townId);
        if (town == null) {
            return;
        }
        TownPlatformDataResponsePacket platformPacket = new TownPlatformDataResponsePacket(townId);
        for (Platform platform : townInterface.getPlatforms()) {
            platformPacket.addPlatform(
                    platform.getId(),
                    platform.getName(),
                    platform.isEnabled(),
                    platform.getStartPos(),
                    platform.getEndPos(),
                    platform.getEnabledDestinations(),
                    platform.getSearchRadius(),
                    platform.getSpread(),
                    platform.getInterfacePos(),
                    platform.getDestinationMode());
        }
        platformPacket.setTownInfo(town.getName(), (int) town.getPopulation(), (int) town.getTouristCount(),
                town.getBoundaryRadius());
        PlatformAccess.getNetworkMessages().sendToPlayer(platformPacket, player);
        DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                "Sent {} platforms to client for visualization", townInterface.getPlatforms().size());
    }
}

