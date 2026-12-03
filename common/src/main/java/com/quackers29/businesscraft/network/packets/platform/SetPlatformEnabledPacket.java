package com.quackers29.businesscraft.network.packets.platform;

import com.quackers29.businesscraft.mc.McCoords;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.PacketContext;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import com.quackers29.businesscraft.block.entity.PlatformInterfaceEntity;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.packets.platform.RefreshPlatformsPacket;
import com.quackers29.businesscraft.network.packets.ui.ClientTownMapCache;
import net.minecraft.world.level.Level;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;

/**
 * Packet for toggling platform enabled state
 */
public class SetPlatformEnabledPacket implements BCPacket {
    private static final Logger LOGGER = LogManager.getLogger();
    private final BlockPos blockPos;
    private final UUID platformId;
    private final boolean enabled;
    
    public SetPlatformEnabledPacket(BlockPos blockPos, UUID platformId, boolean enabled) {
        this.blockPos = blockPos;
        this.platformId = platformId;
        this.enabled = enabled;
    }
    
    /**
     * Encode the packet data into the buffer
     */
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(blockPos);
        buf.writeUUID(platformId);
        buf.writeBoolean(enabled);
    }
    
    /**
     * Serialize packet data for Fabric networking
     */
    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(blockPos);
        buf.writeUUID(platformId);
        buf.writeBoolean(enabled);
    }
    
    /**
     * Decode the packet data from the buffer
     */
    public static SetPlatformEnabledPacket decode(FriendlyByteBuf buf) {
        return new SetPlatformEnabledPacket(buf.readBlockPos(), buf.readUUID(), buf.readBoolean());
    }
    
    /**
     * Handle the packet on the receiving side
     */
    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            // Get player and world from context
            ServerPlayer player = context.sender();
            if (player == null) return;
            
            Level level = player.level();
            
            TownInterfaceEntity townInterface = LoadedTownAccess.getForPlatform(player, blockPos, platformId);
            if (townInterface != null) {
                // Find the platform
                Platform platform = townInterface.getPlatform(platformId);
                if (platform != null) {
                    // Update enabled state
                    platform.setEnabled(enabled);
                    if (level instanceof ServerLevel serverLevel && platform.getInterfacePos() != null) {
                        BlockPos interfacePos = McCoords.pos(platform.getInterfacePos());
                        if (serverLevel.hasChunkAt(interfacePos)
                                && serverLevel.getBlockEntity(interfacePos) instanceof PlatformInterfaceEntity platformInterface) {
                            platformInterface.syncLamp();
                        }
                    }
                    DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS, 
                        "Player {} is setting platform {} enabled state to {} at {}", 
                        player.getName().getString(), platformId, enabled, blockPos);
                    
                    // Sync the town interface
                    townInterface.setChanged();
                    
                    // NEW: Explicitly send BE data packet to the requesting player
                    if (level instanceof ServerLevel serverLevel) {
                        ClientboundBlockEntityDataPacket bePacket = ClientboundBlockEntityDataPacket.create(townInterface);
                        player.connection.send(bePacket);
                        DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                            "Sent explicit BE sync packet to {} for platform {} enabled={} at {}", 
                            player.getName().getString(), platformId, enabled, blockPos);
                    }
                    
                    level.sendBlockUpdated(blockPos, level.getBlockState(blockPos), 
                        level.getBlockState(blockPos), 3);
                    
                    // Notify clients of the update
                    PlatformAccess.getNetworkMessages().sendToAllTrackingChunk(new RefreshPlatformsPacket(blockPos), level, blockPos);
                } else {
                    DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS, 
                        "Failed to set platform {} enabled state - platform not found at {}", 
                        platformId, blockPos);
                }
            }
        });
    }

    public BlockPos getBlockPos() { return blockPos; }
    public UUID getPlatformId() { return platformId; }
    public boolean isEnabled() { return enabled; }
} 
