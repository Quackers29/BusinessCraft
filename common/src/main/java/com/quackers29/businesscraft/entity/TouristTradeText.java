package com.quackers29.businesscraft.entity;

import com.quackers29.businesscraft.economy.JourneyProgress;
import com.quackers29.businesscraft.entity.TouristTradeCatalog.TradeDef;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The words on the tourist screen and its ticket. The deals themselves come from
 * {@link TouristTradeCatalog}.
 */
public final class TouristTradeText {
    private TouristTradeText() {
    }

    /** Short English names used in deal titles, keyed by item path, where the id reads badly. */
    private static final Map<String, String> DEAL_NOUNS = Map.of(
            "copper_ingot", "copper",
            "iron_ingot", "iron",
            "ink_sac", "ink",
            "cocoa_beans", "cocoa",
            "writable_book", "journal",
            "oxeye_daisy", "daisy");

    private static final Set<String> UNCOUNTED = Set.of(
            "bamboo", "bread", "cactus", "coal", "cocoa", "copper", "dried kelp", "ink", "iron", "kelp",
            "leather", "paper", "red sand", "sand", "sandstone", "terracotta", "wheat");

    /** The name of an item in a deal title, from its id so the server's wording is stable. */
    public static String dealNoun(ResourceLocation item) {
        String named = DEAL_NOUNS.get(item.getPath());
        return named != null ? named : item.getPath().replace('_', ' ').replace('/', ' ');
    }

    public static String dealPlural(ResourceLocation item) {
        String noun = dealNoun(item);
        if (UNCOUNTED.contains(noun) || noun.endsWith("s")) {
            return noun;
        }
        if (noun.endsWith("ch") || noun.endsWith("x")) {
            return noun + "es";
        }
        if (noun.length() > 1 && noun.endsWith("y") && "aeiou".indexOf(noun.charAt(noun.length() - 2)) < 0) {
            return noun.substring(0, noun.length() - 1) + "ies";
        }
        return noun + "s";
    }

    public static String lockLabel(TradeDef def, int[] thresholds) {
        int level = def == null ? 2 : def.minLevel();
        String rank = JourneyProgress.tierName(level);
        int at = JourneyProgress.distanceToReach(level, thresholds);
        return "Locked · " + rank + " at " + TouristDisplayFormat.formatDistance(at);
    }

    public static String needLabel(TradeDef def, int have) {
        String item = itemName(def == null ? null : def.costItem());
        int cost = def == null ? 0 : def.costCount();
        return "Needs " + cost + " " + item + " · you have " + Math.max(0, have);
    }

    public static String tradedLabel() {
        return "Already traded this visit";
    }

    public static String offeredLine(int minLevel) {
        if (minLevel <= 1) {
            return "Offered from the first step of the journey.";
        }
        return "Offered once they are " + JourneyProgress.tierName(minLevel) + ".";
    }

    public static String costName(TradeDef def) {
        if (def == null) {
            return "items";
        }
        return itemName(def.costItem());
    }

    public static String itemName(Item item) {
        if (item == null) {
            return "items";
        }
        if (item == Items.BREAD) {
            return "bread";
        }
        if (item == Items.PAPER) {
            return "paper";
        }
        if (item == Items.IRON_INGOT) {
            return "iron";
        }
        if (item == Items.COMPASS) {
            return "compass";
        }
        if (item == Items.CLOCK) {
            return "clock";
        }
        if (item == Items.WHEAT) {
            return "wheat";
        }
        if (item == Items.SAND) {
            return "sand";
        }
        if (item == Items.COAL) {
            return "coal";
        }
        if (item == Items.EMERALD) {
            return "emerald";
        }
        if (item == Items.PUMPKIN_PIE) {
            return "pumpkin pie";
        }
        return item.getDescription().getString().toLowerCase(Locale.ROOT);
    }

    public static String destinationLabel(String destination, boolean anyTown) {
        if (anyTown) {
            return TouristEntity.ANY_TOWN_NAME;
        }
        return blankTo(destination, "Unknown");
    }

    public static String destinationDetail(String destination, boolean anyTown) {
        if (anyTown) {
            return "No town was chosen. They pay the first town they reach.";
        }
        String name = blankTo(destination, "that town");
        return "They pay " + name + " when they arrive.";
    }

    public static String progressLine(double distance, int level, int[] thresholds) {
        double safe = Math.max(0.0, distance);
        String travelled = TouristDisplayFormat.formatDistance(safe) + " travelled";
        Integer next = JourneyProgress.distanceToNext(level, thresholds);
        if (next == null) {
            return travelled + " · " + JourneyProgress.tierName(level);
        }
        int remaining = (int) Math.max(0, Math.ceil(next - safe));
        return travelled + " · " + TouristDisplayFormat.formatDistance(remaining)
                + " to " + JourneyProgress.tierName(level + 1);
    }

    /** Time left label; {@link TouristExpiry#NEVER} reads as no limit. */
    public static String formatRemaining(int seconds) {
        return seconds == TouristExpiry.NEVER ? "No limit" : formatDuration(seconds);
    }

    public static String waitingLine(int journeySeconds, int remainingSeconds, boolean stationary) {
        String out = "Out for " + formatDuration(journeySeconds);
        if (remainingSeconds == TouristExpiry.NEVER) {
            return out + " · no time limit";
        }
        String left = formatDuration(remainingSeconds);
        if (stationary) {
            return out + " · " + left + " left while they wait";
        }
        return out + " · timer paused (" + left + " left)";
    }

    public static String identityLine(String typeName, String lookLabel) {
        String type = typeName == null ? "" : typeName.trim();
        String look = lookLabel == null ? "" : lookLabel.trim();
        if (look.isEmpty()) {
            return type;
        }
        if (type.isEmpty() || look.toLowerCase(Locale.ROOT).endsWith(type.toLowerCase(Locale.ROOT))) {
            return look;
        }
        return type + " · " + look;
    }

    public static String lookLabel(String lookId) {
        if (lookId == null || lookId.isBlank()) {
            return "";
        }
        String[] parts = lookId.trim().split("_");
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                builder.append(part.substring(1));
            }
        }
        return builder.toString();
    }

    /** Minutes only. Under a minute is {@code <1m}. */
    public static String formatDuration(int seconds) {
        if (seconds < 0) {
            return "<1m";
        }
        if (seconds >= 100 * 3600) {
            return "99h+";
        }
        if (seconds < 60) {
            return "<1m";
        }
        int minutes = seconds / 60;
        int hours = minutes / 60;
        minutes %= 60;
        if (hours > 0) {
            return hours + "h " + minutes + "m";
        }
        return minutes + "m";
    }

    private static String blankTo(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }
}
