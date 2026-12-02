package com.quackers29.businesscraft.network.packets.town;

import com.quackers29.businesscraft.api.ITownDataProvider;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.network.packets.misc.BaseBlockEntityPacket;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.network.packets.ui.ClientTownMapCache;

public class SetTownNamePacket extends BaseBlockEntityPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(SetTownNamePacket.class);
    private final String newName;

    public SetTownNamePacket(BlockPos pos, String newName) {
        super(pos);
        this.newName = newName;
    }

    public SetTownNamePacket(FriendlyByteBuf buf) {
        super(buf);
        this.newName = buf.readUtf(ServerPacketGuards.maxTownNameLength());
    }

    public String getNewName() {
        return newName;
    }

    @Override
    public void toBytes(FriendlyByteBuf buf) {
        super.toBytes(buf);
        buf.writeUtf(newName != null ? newName : "", ServerPacketGuards.maxTownNameLength());
    }

    /**
     * Static encode method needed by ModMessages registration
     */
    public static void encode(SetTownNamePacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }

    /**
     * Static decode method needed by ModMessages registration
     */
    public static SetTownNamePacket decode(FriendlyByteBuf buf) {
        return new SetTownNamePacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            handlePacketInReach(context, (player, townBlock) -> {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "Processing SetTownNamePacket for position {} with new name: '{}'",
                        pos, newName);

                ITownDataProvider provider = townBlock.getTownDataProvider();
                if (provider != null && provider instanceof Town town) {
                    // Validate the new name against configured max length and control-character rules
                    int maxLen = ServerPacketGuards.maxTownNameLength();
                    String trimmedName = ServerPacketGuards.sanitizeName(newName, maxLen);
                    if (trimmedName == null) {
                        DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                                "Rejected invalid town name from player {} (maxLen={})",
                                player.getName().getString(), maxLen);
                        player.sendSystemMessage(Component.literal(
                                "Town name must be 1-" + maxLen + " printable characters")
                                .withStyle(ChatFormatting.RED));
                        return;
                    }

                    // Update the name in the Town object
                    town.setName(trimmedName);

                    // Update the town data and make sure to mark it dirty
                    provider.markDirty();

                    // Sync with block entity and client
                    townBlock.syncTownData();

                    // Force a block state update to ensure all clients get the change
                    BlockState state = player.level().getBlockState(pos);
                    player.level().sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);

                    // Only keep one debug log for verification
                    DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS, "Town renamed successfully from {} to {}",
                            town.getName(), trimmedName);

                    // Invalidate client-side caches to ensure UI shows updated name immediately
                    // With the main sync fix, this is less critical but kept as a safety measure
                    ClientTownMapCache.getInstance().clear();
                    DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                            "Cleared ClientTownMapCache after town rename");

                    // Invalidate TownDataCache in the current screen to refresh the overview tab
                    try {
                        com.quackers29.businesscraft.api.ClientHelper clientHelper = PlatformAccess.getClient();
                        if (clientHelper != null) {
                            clientHelper.invalidateTownScreenCache();
                            DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                                    "Invalidated TownDataCache for immediate UI refresh");
                        }
                    } catch (Exception e) {
                        DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS, "Could not invalidate screen cache: {}",
                                e.getMessage());
                    }

                    // Send confirmation message to player
                    player.sendSystemMessage(Component.literal("Town renamed to: ").withStyle(ChatFormatting.GREEN)
                            .append(Component.literal(trimmedName).withStyle(ChatFormatting.GOLD)));
                }
            });
        });
    }
}
