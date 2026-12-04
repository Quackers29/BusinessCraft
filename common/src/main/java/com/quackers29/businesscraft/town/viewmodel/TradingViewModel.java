package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.economy.MarketQuote;
import com.quackers29.businesscraft.economy.TradeSpread;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * View-Model for the trading interface.
 * Contains all pre-calculated display data needed to render the trading screen.
 * This is server-authoritative data - the client simply renders this info.
 */
public class TradingViewModel {

    // Info for each tradable resource
    private final Map<String, TradingResourceInfo> resourceInfo;

    // What selling one of each item pays, keyed by item id
    private final Map<String, ItemQuote> itemQuotes;

    // Global trading settings/status
    private final String currencyName;
    private final String lastUpdatedText;

    private final Desk desk;

    // The receiving player's budget and spread
    private final Budget budget;
    private final TradeSpread spread;

    public TradingViewModel(Map<String, TradingResourceInfo> resourceInfo, Map<String, ItemQuote> itemQuotes,
            String currencyName, String lastUpdatedText, Desk desk, Budget budget, TradeSpread spread) {
        this.spread = spread;
        this.desk = desk;
        this.budget = budget;
        this.resourceInfo = resourceInfo;
        this.itemQuotes = itemQuotes;
        this.currencyName = currencyName;
        this.lastUpdatedText = lastUpdatedText;
    }

    public Desk getDesk() {
        return desk;
    }

    public Budget getBudget() {
        return budget;
    }

    /** This model with one player's daily budget filled in. */
    public TradingViewModel withBudget(Budget value) {
        return new TradingViewModel(resourceInfo, itemQuotes, currencyName, lastUpdatedText, desk, value, spread);
    }

    public TradeSpread getSpread() {
        return spread;
    }

    /** This model with one player's buy and sell multipliers filled in. */
    public TradingViewModel withSpread(TradeSpread value) {
        return new TradingViewModel(resourceInfo, itemQuotes, currencyName, lastUpdatedText, desk, budget, value);
    }

    public Map<String, TradingResourceInfo> getResourceInfo() {
        return Collections.unmodifiableMap(resourceInfo);
    }

    public Map<String, ItemQuote> getItemQuotes() {
        return Collections.unmodifiableMap(itemQuotes);
    }

    /** The server's quote for an item, or null for one it does not list. */
    public ItemQuote getQuote(String itemId) {
        return itemQuotes.get(itemId);
    }

    public String getCurrencyName() {
        return currencyName;
    }

    public String getLastUpdatedText() {
        return lastUpdatedText;
    }

    /**
     * The town's side of the trade screen.
     *
     * @param currencyItemId   item trades are paid in
     * @param salePayoutCap    most currency the town pays for one sale right now
     * @param offers           what the town sells, sorted by name
     */
    public record Desk(String townName, String currencyItemId, int salePayoutCap, List<BuyOffer> offers) {
        public static final Desk EMPTY = new Desk("", "minecraft:emerald", 0, List.of());
    }

    /** One item the town sells from stock. */
    public record BuyOffer(String itemId, String displayName, ItemQuote quote, int available) {
    }

    /** The receiving player's budget at this town today, in currency items. */
    public record Budget(int remaining, int total, String text) {
        public static final Budget NONE = new Budget(0, 0, "");

        public static Budget of(int total, int spent, String currencyName) {
            int left = Math.max(0, total - spent);
            String unit = currencyName.toLowerCase(java.util.Locale.ROOT);
            return new Budget(left, total,
                    "Budget today: " + left + " / " + total + " " + (unit.endsWith("s") ? unit : unit + "s"));
        }

        public boolean exhausted() {
            return remaining <= 0;
        }
    }

    /**
     * Which resource a market item is stocked as and how this town prices it, with the global and town
     * prices of one item formatted for display. Items without a quote cannot be traded.
     */
    public record ItemQuote(String resourceId, MarketQuote market, String globalDisplay, String townDisplay) {
    }

    /**
     * Data record for a single tradable resource.
     */
    public record TradingResourceInfo(
            String resourceId,
            String displayName,
            // Stock information
            String stockDisplay, // e.g. "150 / 500"
            float currentStock, // Raw value for progress bars
            float maxStock, // Raw value for progress bars

            // Price information
            float pricePerUnit, // Raw price
            String priceDisplay, // e.g. "10.5 Emeralds"

            // Transaction flags (server-calculated based on stock/funds)
            boolean canBuy,
            boolean canSell,

            // Status
            String statusText, // e.g. "In Stock", "Full"
            String tooltipText // Detailed tooltip
    ) {
    }
}
