package com.quackers29.businesscraft.network.packets.storage;

import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.PacketContext;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.data.TownPaymentBoard;
import net.minecraft.server.level.ServerLevel;

import java.util.UUID;

/**
 * Server-bound packet for claiming rewards from the payment board
 */
public class PaymentBoardClaimPacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(PaymentBoardClaimPacket.class);

    private final BlockPos townBlockPos;
    private final UUID rewardId;
    private final boolean toBuffer;

    public PaymentBoardClaimPacket(BlockPos townBlockPos, UUID rewardId, boolean toBuffer) {
        this.townBlockPos = townBlockPos;
        this.rewardId = rewardId;
        this.toBuffer = toBuffer;
    }

    public PaymentBoardClaimPacket(FriendlyByteBuf buf) {
        this.townBlockPos = buf.readBlockPos();
        this.rewardId = buf.readUUID();
        this.toBuffer = buf.readBoolean();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBlockPos(townBlockPos);
        buf.writeUUID(rewardId);
        buf.writeBoolean(toBuffer);
    }

    /**
     * Static encode method needed by ModMessages registration
     */
    public static void encode(PaymentBoardClaimPacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }

    /**
     * Static decode method needed by ModMessages registration
     */
    public static PaymentBoardClaimPacket decode(FriendlyByteBuf buf) {
        return new PaymentBoardClaimPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            // Server-side handling
            ServerPlayer player = context.sender();
            DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                    "PaymentBoardClaimPacket.handle() - received claim request from player: {}, rewardId: {}, toBuffer: {}",
                    player != null ? player.getName().getString() : "null", rewardId, toBuffer);

            if (player != null && player.level() instanceof ServerLevel serverLevel) {
                handleServerSide(player, serverLevel);
            } else {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "PaymentBoardClaimPacket.handle() - Invalid player or level state");
            }
        });
    }

    private void handleServerSide(ServerPlayer player, ServerLevel serverLevel) {
        DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                "Processing claim request from player {} for reward {} at {}",
                player.getName().getString(), rewardId, townBlockPos);

        try {
            // Get the town block entity
            var townInterfaceEntity = LoadedTownAccess.getIfLoadedInReach(player, townBlockPos);
            if (townInterfaceEntity != null) {
                // Get the town
                var townId = townInterfaceEntity.getTownId();
                if (townId != null) {
                    Town town = TownManager.get(serverLevel).getTown(townId);
                    if (town != null) {
                        // Attempt to claim the reward
                        TownPaymentBoard.ClaimResult result = town.getPaymentBoard()
                                .claimReward(rewardId, player.getStringUUID(), toBuffer);

                        if (result.isSuccess()) {
                            DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                                    "Successfully claimed reward {} for player {} - {}",
                                    rewardId, player.getName().getString(), result.getMessage());

                            // If not claiming to buffer, try to add items to player inventory
                            if (!toBuffer && !result.getClaimedItems().isEmpty()) {
                                boolean inventoryFull = false;
                                boolean droppedSome = false;
                                for (ItemStack stack : result.getClaimedItems()) {
                                    if (!player.getInventory().add(stack)) {
                                        inventoryFull = true;
                                        // Inventory full - move the remainder to the buffer.
                                        // addToBuffer is all-or-nothing (T-012): if the buffer can't
                                        // take it either, drop at the player's feet instead of
                                        // destroying the items.
                                        if (!town.getPaymentBoard().addStackToBuffer(stack)) {
                                            player.drop(stack.copy(), false);
                                            droppedSome = true;
                                        }
                                    }
                                }

                                if (inventoryFull) {
                                    // Notify town block entity that buffer has changed due to overflow
                                    townInterfaceEntity.onTownBufferChanged();
                                    player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                            droppedSome
                                                    ? "Inventory and buffer storage full - some items were dropped at your feet"
                                                    : "Some items were sent to buffer storage due to full inventory"));
                                }
                            }

                            // Mark town as dirty for saving
                            town.markDirty();

                            // Notify town block entity that buffer has changed
                            townInterfaceEntity.onTownBufferChanged();

                            // Send updated payment board data to client
                            var rewards = town.getPaymentBoard().getUnclaimedRewards();
                            PlatformAccess.getNetworkMessages().sendToPlayer(new PaymentBoardResponsePacket(rewards),
                                    player);

                            // Send updated buffer storage data to client using new slot-based packet
                            var bufferSlots = town.getPaymentBoard().getBufferStorageSlots();
                            PlatformAccess.getNetworkMessages().sendToPlayer(
                                    new com.quackers29.businesscraft.network.packets.storage.BufferSlotStorageResponsePacket(
                                            bufferSlots),
                                    player);

                            // Send success message to player
                            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                    "§a" + result.getMessage()));

                        } else {
                            DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                                    "Failed to claim reward {} for player {} - {}",
                                    rewardId, player.getName().getString(), result.getMessage());

                            // Send failure message to player
                            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                    "§c" + result.getMessage()));
                        }
                    } else {
                        DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                                "No town found for ID: {}", townId);
                        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                "§cError: Town not found"));
                    }
                } else {
                    DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                            "Town block at {} has no town ID", townBlockPos);
                    player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                            "§cError: Town block not properly configured"));
                }
            } else {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "No Town Centre in reach at {}", townBlockPos);
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "§cError: Town Centre is out of reach"));
            }
        } catch (Exception e) {
            LOGGER.error("Error handling claim request from player {}",
                    player.getName().getString(), e);
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§cError: Failed to process claim request"));
        }
    }

    public BlockPos getTownBlockPos() { return townBlockPos; }
    public UUID getRewardId() { return rewardId; }
    public boolean isToBuffer() { return toBuffer; }
}
