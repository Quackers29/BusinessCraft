package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.PacketContext;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.menu.TownInterfaceMenu;

/**
 * Packet to request the server to open the TownInterface menu properly.
 * This ensures proper ContainerData synchronization.
 */
public class OpenTownInterfacePacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(OpenTownInterfacePacket.class);

    private final BlockPos blockPos;

    public OpenTownInterfacePacket(BlockPos blockPos) {
        this.blockPos = blockPos;
    }

    public OpenTownInterfacePacket(FriendlyByteBuf buf) {
        this.blockPos = buf.readBlockPos();
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(blockPos);
    }

    public static void encode(OpenTownInterfacePacket msg, FriendlyByteBuf buf) {
        msg.write(buf);
    }

    public static OpenTownInterfacePacket decode(FriendlyByteBuf buf) {
        return new OpenTownInterfacePacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = context.sender();
            if (player != null) {
                TownInterfaceEntity townInterface = LoadedTownAccess.getIfLoadedInReach(player, blockPos);
                if (townInterface != null) {
                    PlatformAccess.getNetwork().openScreen(player, new MenuProvider() {
                        @Override
                        public Component getDisplayName() {
                            return Component.translatable("block.businesscraft.town_interface");
                        }

                        @Override
                        public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
                            return new TownInterfaceMenu(windowId, inventory, blockPos);
                        }
                    }, blockPos);
                } else {
                    LOGGER.debug("No Town Centre in reach at {}", blockPos);
                }
            }
        });
    }

    public BlockPos getBlockPos() { return blockPos; }
}

