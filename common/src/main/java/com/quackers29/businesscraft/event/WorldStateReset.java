package com.quackers29.businesscraft.event;

import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.MarketPriceHistory;
import com.quackers29.businesscraft.network.packets.ui.MarketGraphSessionManager;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.utils.TouristAllocationTracker;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.server.level.ServerLevel;

/**
 * Releases server-side static state, so nothing leaks into the next world opened in the same
 * game or keeps an unloaded dimension alive. Both loaders call this.
 */
public final class WorldStateReset {
    private WorldStateReset() {
    }

    public static void onLevelUnload(ServerLevel level) {
        PlatformPathSessions.clearDimension(level.dimension());
        TownManager.evict(level);
        ContractBoard.evict(level);
    }

    /** Must run after the server has saved: the market save reads the live prices. */
    public static void onServerStopped() {
        PlatformPathSessions.clearAll();
        PlayerBoundaryTracker.clearAllTrackingData();
        TouristAllocationTracker.clear();
        GlobalMarket.get().unload();
        MarketPriceHistory.get().unload();
        MarketGraphSessionManager.clearAll();
        TownManager.clearInstances();
        ContractBoard.clearInstances();
        BiomeRegistry.bindRegistries(null);
    }
}
