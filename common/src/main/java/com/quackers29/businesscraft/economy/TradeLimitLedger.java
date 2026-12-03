package com.quackers29.businesscraft.economy;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * How many manual trades each player has made today. A limit of 0 or less means no limit.
 * Only the current day is kept.
 */
public class TradeLimitLedger {
    /** One in-game day of server game time, which sleeping and {@code /time} do not move. */
    public static final long TICKS_PER_DAY = 24000L;

    public record Usage(long day, int trades) {
    }

    private final Map<UUID, Usage> usage = new HashMap<>();

    public static long dayOf(long gameTime) {
        return Math.floorDiv(gameTime, TICKS_PER_DAY);
    }

    public int used(UUID player, long day) {
        Usage entry = usage.get(player);
        return entry != null && entry.day() == day ? entry.trades() : 0;
    }

    public boolean canTrade(UUID player, long day, int limit) {
        return limit <= 0 || used(player, day) < limit;
    }

    public void record(UUID player, long day) {
        int trades = used(player, day) + 1;
        usage.values().removeIf(entry -> entry.day() != day);
        usage.put(player, new Usage(day, trades));
    }

    public Map<UUID, Usage> entries() {
        return Collections.unmodifiableMap(usage);
    }

    public void restore(UUID player, Usage entry) {
        usage.put(player, entry);
    }
}
