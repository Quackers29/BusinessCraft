package com.quackers29.businesscraft.network.packets.storage;

import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.PlayerItemExchange;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.network.packets.misc.BaseBlockEntityPacket;
import com.quackers29.businesscraft.network.packets.storage.CommunalStorageResponsePacket;
import com.quackers29.businesscraft.api.PlatformAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import com.quackers29.businesscraft.debug.DebugConfig;

/**
 * Packet for interacting with town communal storage.
 * Allows players to add or remove items from the storage.
 */
public class CommunalStoragePacket extends BaseBlockEntityPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(CommunalStoragePacket.class);
    private final ItemStack itemStack;
    private final int slotId;
    private final boolean isAddOperation; // true = add to storage, false = remove from storage

    public CommunalStoragePacket(BlockPos pos, ItemStack itemStack, int slotId, boolean isAddOperation) {
        super(pos);
        this.itemStack = itemStack;
        this.slotId = slotId;
        this.isAddOperation = isAddOperation;
    }

    public CommunalStoragePacket(FriendlyByteBuf buf) {
        super(buf);
        this.itemStack = buf.readItem();
        this.slotId = buf.readInt();
        this.isAddOperation = buf.readBoolean();
    }

    @Override
    public void toBytes(FriendlyByteBuf buf) {
        super.toBytes(buf);
        buf.writeItem(itemStack);
        buf.writeInt(slotId);
        buf.writeBoolean(isAddOperation);
    }
    
    /**
     * Static encode method needed by ModMessages registration
     */
    public static void encode(CommunalStoragePacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }
    
    /**
     * Static decode method needed by ModMessages registration
     */
    public static CommunalStoragePacket decode(FriendlyByteBuf buf) {
        return new CommunalStoragePacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            // Get the player who sent the packet
            ServerPlayer player = context.sender();
            if (player == null) return;
            
            // If position is null, we can't process the operation
            if (pos == null) {
                LOGGER.warn("Received null position in communal storage packet from player {}", player.getName().getString());
                return;
            }
            
            if (!(player.level() instanceof ServerLevel serverLevel)) {
                LOGGER.warn("Player level is not a ServerLevel");
                return;
            }
            Level level = serverLevel;

            TownInterfaceEntity townInterfaceEntity = LoadedTownAccess.getIfLoadedInReach(player, pos);
            if (townInterfaceEntity == null) {
                return;
            }
            
            // Get the town manager
            TownManager townManager = TownManager.get(serverLevel);
            if (townManager == null) {
                LOGGER.error("Town manager is null");
                return;
            }
            
            // Get the town from the town manager
            Town town = townManager.getTown(townInterfaceEntity.getTownId());
            if (town == null) {
                LOGGER.warn("No town found for town block at position {} for player {}", pos, player.getName().getString());
                return;
            }
            
            if (!ServerPacketGuards.isValidStorageSlot(slotId, true)) {
                LOGGER.debug("Rejected CommunalStoragePacket from {}: invalid slotId {}",
                        player.getName().getString(), slotId);
                return;
            }

            // Special case: If slotId is -1, this is a request for all communal storage data
            if (slotId == -1) {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS, 
                    "Received request for all communal storage data from player {}", player.getName().getString());
                
                // Get the current communal storage contents
                var storageItems = town.getAllCommunalStorageItems();
                
                // Send a response with all communal storage items
                PlatformAccess.getNetworkMessages().sendToPlayer(new CommunalStorageResponsePacket(storageItems), player);
                return;
            }
            
            // Check if the item is empty (only do this check for regular operations, not for data requests)
            if (itemStack.isEmpty()) {
                LOGGER.warn("Empty item in communal storage packet from player {} for slot {}", 
                    player.getName().getString(), slotId);
                return;
            }
            
            int itemCount = itemStack.getCount();
            if (!ServerPacketGuards.isValidItemCount(itemCount)) {
                LOGGER.debug("Rejected CommunalStoragePacket from {}: invalid item count {}",
                        player.getName().getString(), itemCount);
                return;
            }
            Item item = itemStack.getItem();

            boolean success;
            if (isAddOperation) {
                if (!PlayerItemExchange.tryTake(player, item, itemCount)) {
                    player.sendSystemMessage(Component.literal("You don't have enough " +
                            item.getDescription().getString() + " to deposit."));
                    success = false;
                } else {
                    success = town.addToCommunalStorage(item, itemCount);
                    if (!success) {
                        PlayerItemExchange.give(player, item, itemCount);
                    } else {
                        player.sendSystemMessage(Component.literal("Added " + itemCount + " " +
                                item.getDescription().getString() + " to " + town.getName() + "'s communal storage."));
                    }
                }
            } else {
                success = town.addToCommunalStorage(item, -itemCount);
                if (success) {
                    PlayerItemExchange.give(player, item, itemCount);
                    player.sendSystemMessage(Component.literal("Removed " + itemCount + " " +
                            item.getDescription().getString() + " from " + town.getName() + "'s communal storage."));
                } else {
                    player.sendSystemMessage(Component.literal("Not enough " +
                            item.getDescription().getString() + " in communal storage."));
                }
            }
            
            if (success) {
                // Mirror the change into the hopper handler before it can write stale slots back
                townInterfaceEntity.onTownBufferChanged();

                // Mark dirty after storage update
                townManager.markDirty();
                
                // Force the townInterfaceEntity to update and sync
                townInterfaceEntity.setChanged();
                
                // Ensure town data is properly synchronized
                townInterfaceEntity.syncTownData();
                
                // Sync the block entity to update client-side resource cache
                level.sendBlockUpdated(pos, townInterfaceEntity.getBlockState(), townInterfaceEntity.getBlockState(), 
                    Block.UPDATE_ALL);
                
                // Force the TownManager to save changes
                townManager.markDirty();
                
                // Send a response to update the UI
                PlatformAccess.getNetworkMessages().sendToPlayer(new CommunalStorageResponsePacket(town.getAllCommunalStorageItems()), player);
            }
        });
    }

    public ItemStack getItemStack() { return itemStack; }
    public int getSlotId() { return slotId; }
    public boolean isAddOperation() { return isAddOperation; }
} 
