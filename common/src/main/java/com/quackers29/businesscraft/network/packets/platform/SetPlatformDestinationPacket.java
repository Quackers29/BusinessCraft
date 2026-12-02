package com.quackers29.businesscraft.network.packets.platform;

import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.PacketContext;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.network.packets.ui.RefreshDestinationsPacket;
import com.quackers29.businesscraft.debug.DebugConfig;

/**
 * Packet sent from client to server to set a destination for a platform
 */
public class SetPlatformDestinationPacket implements BCPacket {
    private static final Logger LOGGER = LogManager.getLogger();
    private final BlockPos pos;
    private final UUID platformId;
    private final UUID townId;
    private final boolean enabled;
    
    public SetPlatformDestinationPacket(BlockPos pos, UUID platformId, UUID townId, boolean enabled) {
        this.pos = pos;
        this.platformId = platformId;
        this.townId = townId;
        this.enabled = enabled;
    }
    
    public SetPlatformDestinationPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.platformId = buf.readUUID();
        this.townId = buf.readUUID();
        this.enabled = buf.readBoolean();
    }
    
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUUID(platformId);
        buf.writeUUID(townId);
        buf.writeBoolean(enabled);
    }

    /**
     * Serialize packet data for Fabric networking
     */
    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUUID(platformId);
        buf.writeUUID(townId);
        buf.writeBoolean(enabled);
    }

    // Static decode method for Forge network registration
    public static SetPlatformDestinationPacket decode(FriendlyByteBuf buf) {
        return new SetPlatformDestinationPacket(buf);
    }
    
    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            try {
                ServerPlayer player = context.sender();
                if (player == null) {
                    DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS, "SetPlatformDestinationPacket: No player sender");
                    return;
                }

                Level level = player.level();
                TownInterfaceEntity townInterface = LoadedTownAccess.getForPlatform(player, pos, platformId);

                if (townInterface != null) {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS, 
                    "Player {} is setting destination {} to {} for platform {} at {}", 
                    player.getName().getString(), townId, enabled, platformId, pos);
                
                // Find the platform with this ID
                Platform platform = null;
                for (Platform p : townInterface.getPlatforms()) {
                    if (p.getId().equals(platformId)) {
                        platform = p;
                        break;
                    }
                }
                
                if (platform != null) {
                    if (enabled && level instanceof ServerLevel checkLevel) {
                        Town originTown = townInterface.getTown();
                        Town destTown = TownManager.get(checkLevel).getTown(townId);
                        if (destTown == null || (originTown != null && townId.equals(originTown.getId()))) {
                            LOGGER.debug("Rejected SetPlatformDestinationPacket from {}: invalid destination town {}",
                                    player.getName().getString(), townId);
                            return;
                        }
                    }
                    // Set the destination enabled state
                    platform.setDestinationEnabled(townId, enabled);
                    townInterface.setChanged();
                    
                    RefreshDestinationsPacket.sendForPlatform(player, pos, platformId, townInterface, platform);

                    DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "Successfully set destination {} to {} for platform {} at {}",
                        townId, enabled, platformId, pos);
                } else {
                    DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "SetPlatformDestinationPacket: Platform {} not found at {}", platformId, pos);
                }
                } else {
                    DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "SetPlatformDestinationPacket: Block entity at {} is not a TownInterfaceEntity", pos);
                }
            } catch (Exception e) {
                LOGGER.error("Error handling SetPlatformDestinationPacket", e);
                // Don't crash the server, but log the error
            }
        });
    }
    
    public BlockPos getPos() { return pos; }
    public UUID getPlatformId() { return platformId; }
    public UUID getTownId() { return townId; }
    public boolean isEnabled() { return enabled; }
} 
