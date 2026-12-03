package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.menu.TownViewMenu;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Who is looking at one Town Centre and what they are owed: a full view-model set when they open a
 * menu, and a progress refresh on a timer while any of them stays.
 */
public final class TownViewers {
    /** Ticks between progress refreshes while somebody is viewing. */
    public static final int PROGRESS_REFRESH_TICKS = 20;

    /** The menu each viewer was last given a full set for. */
    private final Map<UUID, Object> synced = new HashMap<>();
    private long nextRefresh = -1;

    /** The players whose open menu views the town at {@code town}. Distance alone never counts. */
    public static <P> List<P> of(Iterable<P> players, Function<P, ?> openMenu, BlockPos town) {
        List<P> viewers = new ArrayList<>();
        for (P player : players) {
            if (openMenu.apply(player) instanceof TownViewMenu menu && town.equals(menu.getViewedTownPos())) {
                viewers.add(player);
            }
        }
        return viewers;
    }

    /** The viewers holding a menu they have not had a full set for. Viewers who left are forgotten. */
    public <P> List<P> takeNewcomers(List<P> viewers, Function<P, UUID> id, Function<P, ?> openMenu) {
        Map<UUID, Object> current = new HashMap<>();
        List<P> newcomers = new ArrayList<>();
        for (P viewer : viewers) {
            UUID key = id.apply(viewer);
            Object menu = openMenu.apply(viewer);
            if (synced.get(key) != menu) {
                newcomers.add(viewer);
            }
            current.put(key, menu);
        }
        synced.clear();
        synced.putAll(current);
        return newcomers;
    }

    /** True once per {@link #PROGRESS_REFRESH_TICKS} of continuous viewing. */
    public boolean takeProgressRefresh(long gameTime, boolean viewed) {
        if (!viewed) {
            nextRefresh = -1;
            return false;
        }
        if (nextRefresh >= 0 && gameTime < nextRefresh) {
            return false;
        }
        boolean due = nextRefresh >= 0;
        nextRefresh = gameTime + PROGRESS_REFRESH_TICKS;
        return due;
    }
}
