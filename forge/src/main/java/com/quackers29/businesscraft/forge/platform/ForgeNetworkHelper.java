package com.quackers29.businesscraft.forge.platform;

import com.quackers29.businesscraft.api.NetworkHelper;
import com.quackers29.businesscraft.menu.OpeningDataWriter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraftforge.network.NetworkHooks;

/**
 * Forge implementation of {@link NetworkHelper}.
 */
public class ForgeNetworkHelper implements NetworkHelper {

    @Override
    public void openScreen(Object player, Object menuProvider) {
        if (player instanceof ServerPlayer serverPlayer && menuProvider instanceof MenuProvider menuProv) {
            if (menuProv instanceof OpeningDataWriter writer) {
                NetworkHooks.openScreen(serverPlayer, menuProv, writer::writeOpeningData);
            } else {
                NetworkHooks.openScreen(serverPlayer, menuProv);
            }
        }
    }

    @Override
    public void openScreen(Object player, Object menuProvider, Object blockPos) {
        if (player instanceof ServerPlayer serverPlayer
                && menuProvider instanceof MenuProvider menuProv
                && blockPos instanceof BlockPos pos) {
            NetworkHooks.openScreen(serverPlayer, menuProv, pos);
        } else if (player instanceof ServerPlayer serverPlayer && menuProvider instanceof MenuProvider menuProv) {
            NetworkHooks.openScreen(serverPlayer, menuProv);
        }
    }
}
