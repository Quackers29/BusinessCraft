package com.quackers29.businesscraft.forge.platform;

import com.quackers29.businesscraft.api.NetworkHelper;
import com.quackers29.businesscraft.menu.ScreenOpeningData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraftforge.network.NetworkHooks;

import java.util.function.Consumer;

/**
 * Forge implementation of {@link NetworkHelper}.
 */
public class ForgeNetworkHelper implements NetworkHelper {

    @Override
    public void openScreen(Object player, Object menuProvider) {
        openScreen(player, menuProvider, null);
    }

    @Override
    public void openScreen(Object player, Object menuProvider, Object blockPos) {
        if (player instanceof ServerPlayer serverPlayer && menuProvider instanceof MenuProvider provider) {
            Consumer<FriendlyByteBuf> data = ScreenOpeningData.select(provider, blockPos);
            if (data != null) {
                NetworkHooks.openScreen(serverPlayer, provider, data);
            } else {
                NetworkHooks.openScreen(serverPlayer, provider);
            }
        }
    }
}
