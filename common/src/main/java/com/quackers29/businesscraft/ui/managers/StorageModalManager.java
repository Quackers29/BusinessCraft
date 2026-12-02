package com.quackers29.businesscraft.ui.managers;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.menu.TownInterfaceMenu;
import com.quackers29.businesscraft.network.packets.ui.OpenPaymentBoardPacket;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

/**
 * Manages opening the payment board screen from the town interface.
 */
public class StorageModalManager extends BaseModalManager {

    /**
     * Opens the payment board screen using the server-backed container system.
     */
    public static void showStorageModal(
            Screen parentScreen,
            BlockPos blockPos,
            TownInterfaceMenu townMenu,
            String targetTab) {

        validateParentScreen(parentScreen, "parentScreen");

        com.quackers29.businesscraft.api.ClientHelper clientHelper = PlatformAccess.getClient();
        if (clientHelper == null) {
            throw new IllegalStateException("ClientHelper not available when creating payment board screen");
        }

        Object playerObj = clientHelper.getClientPlayer();
        if (!(playerObj instanceof Player)) {
            throw new IllegalStateException("Player cannot be null when creating payment board screen");
        }

        PlatformAccess.getNetworkMessages().sendToServer(new OpenPaymentBoardPacket(blockPos));
    }
}
