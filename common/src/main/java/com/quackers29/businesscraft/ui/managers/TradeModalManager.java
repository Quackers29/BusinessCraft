package com.quackers29.businesscraft.ui.managers;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.packets.ui.OpenTradeMenuPacket;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;

/**
 * Opens the trade screen. The server owns the trade menu, so this only requests it.
 */
public class TradeModalManager extends BaseModalManager {

    /**
     * Asks the server to open the trade screen.
     *
     * @param parentScreen The town screen the player came from
     * @param blockPos The position of the town block
     */
    public static void showTradeResourcesModal(Screen parentScreen, BlockPos blockPos) {
        validateParentScreen(parentScreen, "parentScreen");

        // Save the active tab so Back returns to it
        prepareParentScreen(parentScreen);

        PlatformAccess.getNetworkMessages().sendToServer(new OpenTradeMenuPacket(blockPos));
    }
}
