package com.quackers29.businesscraft.fabric.platform;

import com.quackers29.businesscraft.api.NetworkHelper;
import com.quackers29.businesscraft.menu.OpeningDataWriter;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Fabric implementation of {@link NetworkHelper}.
 */
public class FabricNetworkHelper implements NetworkHelper {

    @Override
    public void openScreen(Object player, Object menuProvider) {
        openScreen(player, menuProvider, null);
    }

    @Override
    public void openScreen(Object player, Object menuProvider, Object blockPos) {
        if (player instanceof ServerPlayer serverPlayer && menuProvider instanceof MenuProvider provider) {
            if (provider instanceof OpeningDataWriter writer) {
                ExtendedScreenHandlerFactory factory = new ExtendedScreenHandlerFactory() {
                    @Override
                    public AbstractContainerMenu createMenu(int syncId, Inventory inv, Player p) {
                        return provider.createMenu(syncId, inv, p);
                    }

                    @Override
                    public Component getDisplayName() {
                        return provider.getDisplayName();
                    }

                    @Override
                    public void writeScreenOpeningData(ServerPlayer p, FriendlyByteBuf buf) {
                        writer.writeOpeningData(buf);
                    }
                };
                serverPlayer.openMenu(factory);
            } else if (provider instanceof ExtendedScreenHandlerFactory) {
                serverPlayer.openMenu(provider);
            } else {
                ExtendedScreenHandlerFactory factory = new ExtendedScreenHandlerFactory() {
                    @Override
                    public AbstractContainerMenu createMenu(int syncId, Inventory inv, Player p) {
                        return provider.createMenu(syncId, inv, p);
                    }

                    @Override
                    public Component getDisplayName() {
                        return provider.getDisplayName();
                    }

                    @Override
                    public void writeScreenOpeningData(ServerPlayer p, FriendlyByteBuf buf) {
                        if (blockPos instanceof BlockPos pos) {
                            buf.writeBlockPos(pos);
                        }
                    }
                };
                serverPlayer.openMenu(factory);
            }
        }
    }
}
