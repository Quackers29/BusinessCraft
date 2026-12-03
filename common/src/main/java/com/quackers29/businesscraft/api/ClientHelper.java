package com.quackers29.businesscraft.api;

import net.minecraft.core.BlockPos;

public interface ClientHelper {
    Object getMinecraft();

    Object getClientLevel();

    Object getCurrentScreen();

    Object getFont();

    void executeOnClientThread(Runnable runnable);

    boolean isOnClientThread();

    Object getSoundManager();

    Object getClientPlayer();

    default Object getPlayer() {
        return getClientPlayer();
    }

    void invalidateTownScreenCache();

    void refreshPlatformScreen(boolean force);

}
