package com.quackers29.businesscraft.network.packets.platform;

import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.api.PlatformAccess;
import net.minecraft.world.level.Level;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.debug.DebugConfig;

/**
 * Packet for setting a platform's path
 */
public class SetPlatformPathPacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(SetPlatformPathPacket.class);
    private final BlockPos blockPos;
    private final UUID platformId;
    private final BlockPos startPos;
    private final BlockPos endPos;
    
    public SetPlatformPathPacket(BlockPos blockPos, UUID platformId, BlockPos startPos, BlockPos endPos) {
        this.blockPos = blockPos;
        this.platformId = platformId;
        this.startPos = startPos;
        this.endPos = endPos;
    }
    
    /**
     * Encode the packet data into the buffer
     */
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(blockPos);
        buf.writeUUID(platformId);
        buf.writeBlockPos(startPos);
        buf.writeBlockPos(endPos);
    }
    
    /**
     * Serialize packet data for Fabric networking
     */
    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(blockPos);
        buf.writeUUID(platformId);
        buf.writeBlockPos(startPos);
        buf.writeBlockPos(endPos);
    }
    
    /**
     * Decode the packet data from the buffer
     */
    public static SetPlatformPathPacket decode(FriendlyByteBuf buf) {
        return new SetPlatformPathPacket(
            buf.readBlockPos(),
            buf.readUUID(),
            buf.readBlockPos(),
            buf.readBlockPos()
        );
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
            
            // Check if the block entity is valid
            TownInterfaceEntity townInterface = LoadedTownAccess.getForPlatform(player, blockPos, platformId);
            if (townInterface != null) {
                // Find the platform
                Platform platform = townInterface.getPlatform(platformId);
                if (platform != null) {
                    if (!(level instanceof ServerLevel serverLevel)
                            || !level.isInWorldBounds(startPos)
                            || !level.isInWorldBounds(endPos)) {
                        LOGGER.debug("Rejected SetPlatformPathPacket from {}: out-of-bounds positions {} / {}",
                                player.getName().getString(), startPos, endPos);
                        return;
                    }
                    UUID townId = townInterface.getTownId();
                    Town town = townId != null ? TownManager.get(serverLevel).getTown(townId) : null;
                    if (town == null) {
                        return;
                    }
                    int boundaryRadius = town.getBoundaryRadius();
                    if (!ServerPacketGuards.withinTownBoundary(startPos, blockPos, boundaryRadius)
                            || !ServerPacketGuards.withinTownBoundary(endPos, blockPos, boundaryRadius)) {
                        LOGGER.debug("Rejected SetPlatformPathPacket from {}: path endpoints outside boundary radius {}",
                                player.getName().getString(), boundaryRadius);
                        return;
                    }
                    // Update start and end positions
                    platform.setStartPos(startPos);
                    platform.setEndPos(endPos);
                    DebugConfig.debug(LOGGER, DebugConfig.PLATFORM_SYSTEM, "Updated platform {} path from {} to {}", platformId, startPos, endPos);
                    
                    // Sync the town interface
                    townInterface.setChanged();
                    level.sendBlockUpdated(blockPos, level.getBlockState(blockPos), 
                        level.getBlockState(blockPos), 3);
                }
            }
        });
    }

    public BlockPos getBlockPos() { return blockPos; }
    public UUID getPlatformId() { return platformId; }
    public BlockPos getStartPos() { return startPos; }
    public BlockPos getEndPos() { return endPos; }
} 
