package com.quackers29.businesscraft.economy;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The emerald value each player has traded with each town today. Sales and purchases both count.
 * Only the current day is kept.
 */
public class TradeBudgetLedger {
    /** One in-game day of server game time, which sleeping and {@code /time} do not move. */
    public static final long TICKS_PER_DAY = 24000L;

    public record Key(UUID player, UUID town) {
    }

    public record Usage(long day, int spent) {
    }

    private final Map<Key, Usage> usage = new HashMap<>();

    public static long dayOf(long gameTime) {
        return Math.floorDiv(gameTime, TICKS_PER_DAY);
    }

    public int spent(UUID player, UUID town, long day) {
        Usage entry = usage.get(new Key(player, town));
        return entry != null && entry.day() == day ? entry.spent() : 0;
    }

    /** What is left of today's {@code budget}; 0 once it is used up or has shrunk below what was traded. */
    public int remaining(UUID player, UUID town, long day, int budget) {
        return Math.max(0, budget - spent(player, town, day));
    }

    public void record(UUID player, UUID town, long day, int value) {
        int total = spent(player, town, day) + value;
        usage.values().removeIf(entry -> entry.day() != day);
        usage.put(new Key(player, town), new Usage(day, total));
    }

    public Map<Key, Usage> entries() {
        return Collections.unmodifiableMap(usage);
    }

    public void restore(Key key, Usage entry) {
        usage.put(key, entry);
    }
}
