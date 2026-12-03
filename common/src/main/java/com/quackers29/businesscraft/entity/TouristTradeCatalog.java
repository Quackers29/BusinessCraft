package com.quackers29.businesscraft.entity;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.CsvConfig;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.economy.JourneyProgress;
import com.quackers29.businesscraft.entity.tourist.TouristLook;
import com.quackers29.businesscraft.entity.tourist.TouristLooks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Server side tourist deals, loaded from {@code tourist_trades.csv}, plus the Travel Ticket.
 * <p>
 * A list in the file is {@code type:<tourist type>} or {@code look:<look id>}. A look with rows
 * of its own uses them; every other look uses the rows of its type. The Travel Ticket is defined
 * here and is always the first row. The server sends the resolved rows to the tourist screen, so
 * the client never reads this class's lists. The distance fare is not part of this catalog.
 */
public final class TouristTradeCatalog {
    public enum RowState {
        READY, NEED, LOCKED, TRADED
    }

    public record TradeDef(
            String id,
            Item costItem,
            int costCount,
            Item resultItem,
            int resultCount,
            int minLevel,
            float priceMultiplier,
            String title,
            String detail) {
    }

    /**
     * Snapshot the ticket lore is built from. Rank and distance are display-only;
     * they do not change the items exchanged.
     */
    public record TradeContext(
            String origin,
            String destination,
            boolean anyTown,
            String rankName,
            double distanceMeters,
            String journeyTime,
            String timeLeft,
            boolean stationary) {
    }

    /** One parsed CSV row. Items are looked up when used, after every mod has registered them. */
    private record Row(String id, ResourceLocation cost, int costCount, ResourceLocation result, int resultCount,
            int minLevel) {
    }

    public static final String CONFIG_FILE_NAME = "tourist_trades.csv";
    private static final String HEADER = "list,deal_id,cost_item,cost_count,result_item,result_count,min_level";
    private static final String TYPE_PREFIX = "type:";
    private static final String LOOK_PREFIX = "look:";
    private static final String TICKET_ID = "ticket";
    /** The used-deals mask has one bit per row. */
    public static final int MAX_ROWS = 31;
    private static final int MAX_LEVEL = 5;
    private static final float PRICE_MULTIPLIER = 0.05f;

    private static final TradeDef TICKET = def(TICKET_ID, Items.PAPER, 1, Items.PAPER, 1, 1, "Travel Ticket");

    /** Immutable snapshot keyed by list name; a reload publishes a new map. */
    private static volatile Map<String, List<Row>> lists = Map.of();

    private TouristTradeCatalog() {
    }

    /** Reads {@code tourist_trades.csv}, installing the bundled copy when missing. */
    public static void load() {
        ValidationReport report = ValidationReport.current();
        Map<String, List<Row>> loaded = new LinkedHashMap<>();
        for (CsvConfig.Row csv : CsvConfig.readTable(PlatformAccess.platform.getConfigDirectory(), CONFIG_FILE_NAME,
                HEADER, 7)) {
            String[] parts = csv.columns();
            // A commented out row such as "#type:sightseer,..." looks like a tag row to the CSV reader
            if (parts[0].startsWith("#")) {
                continue;
            }
            String list = parts[0].toLowerCase(Locale.ROOT);
            if (!isTypeList(list) && !(list.startsWith(LOOK_PREFIX) && list.length() > LOOK_PREFIX.length())) {
                report.error(CONFIG_FILE_NAME, csv.lineNumber(), "unknown list '" + parts[0]
                        + "'; use type:<tourist type> or look:<look id>; row skipped");
                continue;
            }
            Row row;
            try {
                row = parseRow(parts);
            } catch (IllegalArgumentException e) {
                report.error(CONFIG_FILE_NAME, csv.lineNumber(), e.getMessage() + "; row skipped");
                continue;
            }
            List<Row> rows = loaded.computeIfAbsent(list, key -> new ArrayList<>());
            String clash = clash(rows, row);
            if (clash != null) {
                report.error(CONFIG_FILE_NAME, csv.lineNumber(), clash + " in " + list + "; row skipped");
                continue;
            }
            rows.add(row);
        }
        loaded.entrySet().removeIf(entry -> {
            int size = entry.getValue().size() + 1;
            if (size <= MAX_ROWS) {
                return false;
            }
            String fallback = entry.getKey().startsWith(LOOK_PREFIX)
                    ? "that look uses its type's deals" : "that type offers only the Travel Ticket";
            report.error(CONFIG_FILE_NAME, entry.getKey(), "resolves to " + size + " rows with the Travel Ticket; the limit is "
                    + MAX_ROWS + ". The whole list is ignored and " + fallback);
            return true;
        });
        loaded.replaceAll((key, rows) -> List.copyOf(rows));
        lists = Collections.unmodifiableMap(loaded);
        checkLookIds();
    }

    /**
     * Reports {@code look:} lists that name no known look. Before the datapack looks have loaded
     * this is only a warning, because a datapack may still add the look. Their rows are never used.
     */
    public static void checkLookIds() {
        ValidationReport report = ValidationReport.current();
        Set<String> known = new java.util.HashSet<>();
        for (TouristLook look : TouristLooks.all()) {
            known.add(LOOK_PREFIX + look.id());
        }
        for (String list : lists.keySet()) {
            if (!list.startsWith(LOOK_PREFIX) || known.contains(list)) {
                continue;
            }
            if (TouristLooks.fromDatapacks()) {
                report.error(CONFIG_FILE_NAME, list, "unknown look id; its rows are ignored");
            } else {
                report.warning(CONFIG_FILE_NAME, list,
                        "unknown look id; its rows are ignored unless a datapack adds that look");
            }
        }
    }

    private static boolean isTypeList(String list) {
        for (TouristType type : TouristType.values()) {
            if (list.equals(typeList(type))) {
                return true;
            }
        }
        return false;
    }

    private static String typeList(TouristType type) {
        return TYPE_PREFIX + type.name().toLowerCase(Locale.ROOT);
    }

    private static Row parseRow(String[] parts) {
        String id = parts[1];
        if (id.isEmpty() || id.length() > 64 || TICKET_ID.equals(id)) {
            throw new IllegalArgumentException(
                    "deal_id must be 1 to 64 characters and not '" + TICKET_ID + "', was '" + id + "'");
        }
        ResourceLocation cost = itemId(parts[2], "cost_item");
        ResourceLocation result = itemId(parts[4], "result_item");
        int costCount = count(parts[3], "cost_count", maxStack(cost));
        int resultCount = count(parts[5], "result_count", maxStack(result));
        int minLevel = count(parts[6], "min_level", MAX_LEVEL);
        return new Row(id, cost, costCount, result, resultCount, minLevel);
    }

    private static ResourceLocation itemId(String text, String column) {
        ResourceLocation id = text.isEmpty() ? null : ResourceLocation.tryParse(text);
        if (id == null) {
            throw new IllegalArgumentException(column + " '" + text + "' is not an item id");
        }
        if (item(id) == null) {
            throw new IllegalArgumentException(column + " '" + text + "' is an unknown item");
        }
        return id;
    }

    private static Item item(ResourceLocation id) {
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        return item == Items.AIR ? null : item;
    }

    private static int maxStack(ResourceLocation id) {
        return item(id).getMaxStackSize();
    }

    private static int count(String text, String column, int max) {
        int value;
        try {
            value = Integer.parseInt(text);
        } catch (NumberFormatException e) {
            value = 0;
        }
        if (value < 1 || value > max) {
            throw new IllegalArgumentException(column + " must be a whole number from 1 to " + max + ", was '" + text + "'");
        }
        return value;
    }

    /** Why a row cannot join this list, or null. Offers are matched to rows by what is exchanged. */
    private static String clash(List<Row> rows, Row row) {
        if (sameExchange(row, TICKET.costItem(), TICKET.costCount(), TICKET.resultItem(), TICKET.resultCount())) {
            return "deal " + row.id() + " exchanges the same items as the Travel Ticket";
        }
        for (Row other : rows) {
            if (other.id().equals(row.id())) {
                return "duplicate deal_id '" + row.id() + "'";
            }
            if (sameExchange(row, item(other.cost()), other.costCount(), item(other.result()), other.resultCount())) {
                return "deal " + row.id() + " exchanges the same items as " + other.id();
            }
        }
        return null;
    }

    private static boolean sameExchange(Row row, Item cost, int costCount, Item result, int resultCount) {
        return item(row.cost()) == cost && row.costCount() == costCount
                && item(row.result()) == result && row.resultCount() == resultCount;
    }

    /** The ticket and every loaded deal of every list. */
    public static List<TradeDef> all() {
        List<TradeDef> every = new ArrayList<>();
        every.add(TICKET);
        for (List<Row> rows : lists.values()) {
            for (Row row : rows) {
                every.add(toDef(row));
            }
        }
        return List.copyOf(every);
    }

    /** Trades this look shows, including ones still locked by rank. The ticket is first. */
    public static List<TradeDef> forLook(String lookId) {
        Map<String, List<Row>> snapshot = lists;
        List<Row> rows = lookId == null ? null : snapshot.get(LOOK_PREFIX + lookId);
        if (rows == null) {
            rows = snapshot.getOrDefault(typeList(typeOf(lookId)), List.of());
        }
        List<TradeDef> defs = new ArrayList<>(rows.size() + 1);
        defs.add(TICKET);
        for (Row row : rows) {
            defs.add(toDef(row));
        }
        return List.copyOf(defs);
    }

    private static TouristType typeOf(String lookId) {
        for (TouristLook look : TouristLooks.all()) {
            if (look.id().equals(lookId) && look.type() != null) {
                return look.type();
            }
        }
        return TouristType.SIGHTSEER;
    }

    public static TradeDef findDef(String lookId, String id) {
        for (TradeDef def : forLook(lookId)) {
            if (def.id().equals(id)) {
                return def;
            }
        }
        return null;
    }

    private static TradeDef toDef(Row row) {
        Item cost = item(row.cost());
        Item result = item(row.result());
        return def(row.id(), cost, row.costCount(), result, row.resultCount(), row.minLevel(),
                title(row.cost(), row.costCount(), row.result(), row.resultCount()));
    }

    private static TradeDef def(String id, Item cost, int costCount, Item result, int resultCount, int minLevel,
            String title) {
        return new TradeDef(id, cost, costCount, result, resultCount, minLevel, PRICE_MULTIPLIER, title,
                TouristTradeText.offeredLine(minLevel));
    }

    private static String title(ResourceLocation cost, int costCount, ResourceLocation result, int resultCount) {
        String got = resultCount == 1
                ? capitalize(TouristTradeText.dealNoun(result))
                : resultCount + " " + TouristTradeText.dealPlural(result);
        return got + " for " + costCount + " " + TouristTradeText.dealNoun(cost);
    }

    private static String capitalize(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    public static MerchantOffers offersFor(int level, TradeContext context, String lookId) {
        MerchantOffers offers = new MerchantOffers();
        for (TradeDef def : forLook(lookId)) {
            if (level >= def.minLevel()) {
                offers.add(toOffer(def, context));
            }
        }
        return offers;
    }

    public static MerchantOffer toOffer(TradeDef def, TradeContext context) {
        ItemStack cost = new ItemStack(def.costItem(), def.costCount());
        ItemStack result = TICKET_ID.equals(def.id())
                ? ticketStack(context)
                : new ItemStack(def.resultItem(), def.resultCount());
        return new MerchantOffer(cost, result, 1, 0, def.priceMultiplier());
    }

    /**
     * The old untradeable first row (barrier → paper). Showcase uses it to
     * photograph the vanilla merchant screen. Players never see it.
     */
    public static MerchantOffer legacyInfoOffer(TradeContext context) {
        ItemStack info = new ItemStack(Items.PAPER);
        info.setHoverName(Component.literal("Tourist Information").withStyle(ChatFormatting.GOLD));
        String origin = blankTo(context.origin(), "Unknown");
        String destination = blankTo(context.destination(), "Unknown");
        setLore(info, List.of(
                Component.literal("Origin: " + origin),
                Component.literal("Destination: " + destination),
                Component.literal("Journey Time: " + blankTo(context.journeyTime(), "0s")),
                Component.literal("Time Remaining: " + blankTo(context.timeLeft(), "0s")),
                Component.literal("Distance Traveled: " + String.format(Locale.ROOT, "%.1f", context.distanceMeters()) + "m"),
                Component.literal("Status: " + (context.stationary() ? "Stationary" : "Moving"))));
        return new MerchantOffer(new ItemStack(Items.BARRIER), info, 1, 0, 0.0f);
    }

    public static MerchantOffers offersForVanillaScreenshot(int level, TradeContext context, String lookId) {
        MerchantOffers offers = new MerchantOffers();
        offers.add(legacyInfoOffer(context));
        offers.addAll(offersFor(level, context, lookId));
        return offers;
    }

    public static ItemStack ticketStack(TradeContext context) {
        ItemStack ticket = new ItemStack(Items.PAPER);
        ticket.setHoverName(Component.literal("Travel Ticket").withStyle(ChatFormatting.GOLD));
        setLore(ticket, ticketLore(context));
        return ticket;
    }

    public static List<Component> ticketLore(TradeContext context) {
        String origin = blankTo(context.origin(), "Unknown");
        String destination = TouristTradeText.destinationLabel(context.destination(), context.anyTown());
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("From: " + origin).withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("To: " + destination).withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("A paper souvenir from this tourist.").withStyle(ChatFormatting.WHITE));
        if (context.anyTown()) {
            lines.add(Component.literal("Any Town means no destination was chosen.").withStyle(ChatFormatting.DARK_GRAY));
            lines.add(Component.literal("They pay the first town they reach.").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            lines.add(Component.literal("They pay " + destination + " when they arrive.").withStyle(ChatFormatting.DARK_GRAY));
        }
        String rank = blankTo(context.rankName(), JourneyProgress.tierName(1));
        lines.add(Component.literal(rank + " · " + TouristDisplayFormat.formatDistance(Math.max(0.0, context.distanceMeters()))
                + " travelled").withStyle(ChatFormatting.YELLOW));
        return lines;
    }

    public static void copyUses(MerchantOffers from, MerchantOffers to) {
        if (from == null || to == null) {
            return;
        }
        for (MerchantOffer next : to) {
            for (MerchantOffer old : from) {
                if (sameDeal(old, next)) {
                    for (int i = 0; i < old.getUses(); i++) {
                        next.increaseUses();
                    }
                    break;
                }
            }
        }
    }

    public static boolean sameDeal(MerchantOffer left, MerchantOffer right) {
        return sameStack(left.getBaseCostA(), right.getBaseCostA())
                && sameStack(left.getCostB(), right.getCostB())
                && sameStack(left.getResult(), right.getResult());
    }

    public static int usesMask(MerchantOffers offers, List<TradeDef> defs) {
        int mask = 0;
        if (offers == null || defs == null) {
            return mask;
        }
        int limit = Math.min(defs.size(), MAX_ROWS);
        for (int i = 0; i < limit; i++) {
            MerchantOffer offer = find(offers, defs.get(i));
            if (offer != null && offer.isOutOfStock()) {
                mask |= 1 << i;
            }
        }
        return mask;
    }

    public static MerchantOffer find(MerchantOffers offers, TradeDef def) {
        if (offers == null || def == null) {
            return null;
        }
        for (MerchantOffer offer : offers) {
            if (matches(def, offer)) {
                return offer;
            }
        }
        return null;
    }

    public static boolean matches(TradeDef def, MerchantOffer offer) {
        if (offer == null || def == null) {
            return false;
        }
        if (!offer.getCostB().isEmpty()) {
            return false;
        }
        return offer.getBaseCostA().is(def.costItem())
                && offer.getBaseCostA().getCount() == def.costCount()
                && offer.getResult().is(def.resultItem())
                && offer.getResult().getCount() == def.resultCount();
    }

    public static boolean isUsed(int usesMask, int index) {
        return index >= 0 && index < MAX_ROWS && (usesMask & (1 << index)) != 0;
    }

    public static RowState rowState(int level, int have, boolean used, TradeDef def) {
        if (def == null || level < def.minLevel()) {
            return RowState.LOCKED;
        }
        if (used) {
            return RowState.TRADED;
        }
        if (have < def.costCount()) {
            return RowState.NEED;
        }
        return RowState.READY;
    }

    public static int countOf(List<ItemStack> stacks, Item item) {
        if (stacks == null || item == null) {
            return 0;
        }
        int total = 0;
        for (ItemStack stack : stacks) {
            if (stack != null && stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static boolean sameStack(ItemStack left, ItemStack right) {
        if (left.isEmpty() && right.isEmpty()) {
            return true;
        }
        if (left.isEmpty() || right.isEmpty()) {
            return false;
        }
        return ItemStack.isSameItem(left, right) && left.getCount() == right.getCount();
    }

    private static void setLore(ItemStack stack, List<Component> lines) {
        ListTag lore = new ListTag();
        for (Component line : lines) {
            lore.add(StringTag.valueOf(Component.Serializer.toJson(line)));
        }
        stack.getOrCreateTagElement("display").put("Lore", lore);
    }

    private static String blankTo(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }
}
