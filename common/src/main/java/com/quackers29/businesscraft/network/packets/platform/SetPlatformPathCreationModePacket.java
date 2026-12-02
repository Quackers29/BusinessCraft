package com.quackers29.businesscraft.network.packets.platform;

import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.PacketContext;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.platform.PlatformPathSync;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.event.PlatformPathSessions;
import com.quackers29.businesscraft.debug.DebugConfig;

/**
 * Packet sent from client to server to set platform path creation mode
 */
public class SetPlatformPathCreationModePacket implements BCPacket {
    private static final Logger LOGGER = LogManager.getLogger();
    private final BlockPos pos;
    private final UUID platformId;
    private final boolean mode;
    
    public SetPlatformPathCreationModePacket(BlockPos pos, UUID platformId, boolean mode) {
        this.pos = pos;
        this.platformId = platformId;
        this.mode = mode;
    }
    
    public SetPlatformPathCreationModePacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.platformId = buf.readUUID();
        this.mode = buf.readBoolean();
    }
    
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUUID(platformId);
        buf.writeBoolean(mode);
    }

    /**
     * Serialize packet data for Fabric networking
     */
    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUUID(platformId);
        buf.writeBoolean(mode);
    }

    // Static decode method for Forge network registration
    public static SetPlatformPathCreationModePacket decode(FriendlyByteBuf buf) {
        return new SetPlatformPathCreationModePacket(buf);
    }
    
    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = context.sender();
            if (player == null) return;
            
            if (!mode) {
                // Leaving path mode only clears this player's own session, so it needs no reach.
                PlatformPathSessions.clear(player.getUUID());
                return;
            }
            TownInterfaceEntity townInterface = LoadedTownAccess.getForPlatform(player, pos, platformId);
            if (townInterface != null) {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS, 
                    "Player {} is setting platform {} path creation mode to {} at {}", 
                    player.getName().getString(), platformId, mode, pos);
                
                Platform platform = townInterface.getPlatform(platformId);
                if (platform == null) {
                    LOGGER.debug("Rejected SetPlatformPathCreationModePacket: unknown platform {} at {}", platformId, pos);
                    return;
                }
                PlatformPathSessions.begin(player.getUUID(), player.level().dimension(), pos, platformId);
                PlatformPathSync.show(player, townInterface, platform);
                
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS, 
                    "Successfully set platform {} path creation mode to {} at {}", 
                    platformId, mode, pos);
            }
        });
    }

    public BlockPos getPos() { return pos; }
    public UUID getPlatformId() { return platformId; }
    public boolean getMode() { return mode; }
} 
