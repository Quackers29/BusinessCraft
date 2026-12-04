package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.MarketQuote;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.economy.TownMarket;
import com.quackers29.businesscraft.economy.TradeSpread;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.service.TownStockService;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

/**
 * Server-side builder for TradingViewModel.
 * Encapsulates all business logic for trading states, prices, and stock levels.
 */
public class TradingViewModelBuilder {

    private static final ThreadLocal<DecimalFormat> PRICE_FORMAT =
            ThreadLocal.withInitial(() -> new DecimalFormat("#,##0.##"));
    private static final ThreadLocal<DecimalFormat> OFFER_PRICE_FORMAT =
            ThreadLocal.withInitial(() -> new DecimalFormat("#,##0.###"));
    private static final ThreadLocal<DecimalFormat> STOCK_FORMAT =
            ThreadLocal.withInitial(() -> new DecimalFormat("#,##0"));

    public static TradingViewModel build(Town town) {
        if (town == null) {
            return new TradingViewModel(Map.of(), Map.of(), "Unknown", "No Town Data",
                    TradingViewModel.Desk.EMPTY, TradingViewModel.Allowance.UNLIMITED, TradeSpread.STANDARD);
        }

        Map<String, TradingViewModel.TradingResourceInfo> infoMap = new HashMap<>();
        TownStockService stockService = town.getStockService();

        // Determine currency name once
        String currencyName = "Emeralds";
        ResourceId currencyItem = ResourceId.EMERALD;
        ResourceId configured = ResourceId.tryParse(EconomyConfig.get().currencyItem);
        if (McIds.exists(configured)) {
            currencyName = McIds.displayName(configured);
            currencyItem = configured;
        }

        // Every registered resource (from CSV)
        // This ensures we show items that might have 0 stock but are "known" to the
        // system
        for (ResourceType type : ResourceRegistry.getAll()) {
            String id = type.getId();

            float stock = stockService.getStock(id);
            float cap = stockService.getStorageCap(id);
            // Use GlobalMarket price instead of static base value
            float price = GlobalMarket.get().getPrice(id);

            String displayName = type.getId();
            if (McIds.exists(type.getCanonicalItemId())) {
                displayName = McIds.displayName(type.getCanonicalItemId());
            }

            addResourceInfo(infoMap, id, displayName, stock, cap, price, currencyName, town, currencyItem);
        }

        String currencyId = TownStockService.idFor(currencyItem);
        float currencyValue = TownStockService.unitValue(currencyItem);
        long townFunds = (long) (town.getResourceCount(currencyId) / (double) currencyValue);
        Map<String, TradingViewModel.ItemQuote> quotes = quoteItems(town, currencyId);
        TradingViewModel.Desk desk = new TradingViewModel.Desk(town.getName(), currencyItem.toString(),
                (int) Math.max(0, Math.min(townFunds, EconomyConfig.get().tradingMaxPaymentPerTrade)),
                buyOffers(town, quotes));

        return new TradingViewModel(infoMap, quotes, currencyName,
                "Updated: " + java.time.LocalTime.now().toString(), desk, TradingViewModel.Allowance.UNLIMITED,
                TradeSpread.STANDARD);
    }

    /** What the town can sell: each stocked market resource as its canonical item. */
    private static List<TradingViewModel.BuyOffer> buyOffers(Town town,
            Map<String, TradingViewModel.ItemQuote> quotes) {
        List<TradingViewModel.BuyOffer> offers = new ArrayList<>();
        for (ResourceType type : ResourceRegistry.getAll()) {
            ResourceId item = TownStockService.itemIdFor(type.getId());
            TradingViewModel.ItemQuote quote = item == null ? null : quotes.get(item.toString());
            if (quote == null || !quote.resourceId().equals(type.getId())) {
                continue;
            }
            int available = (int) Math.min(Integer.MAX_VALUE,
                    town.getResourceCount(type.getId()) / (double) TownStockService.unitValue(item) + 1.0e-4);
            if (available > 0) {
                offers.add(new TradingViewModel.BuyOffer(item.toString(), McIds.displayName(item), quote, available));
            }
        }
        offers.sort(Comparator.comparing(TradingViewModel.BuyOffer::displayName)
                .thenComparing(TradingViewModel.BuyOffer::itemId));
        return offers;
    }

    /** A quote for every item that stocks a resource traded on the market, except the currency. */
    private static Map<String, TradingViewModel.ItemQuote> quoteItems(Town town, String currencyId) {
        java.util.Set<ResourceId> items = new java.util.HashSet<>();
        for (ResourceType type : ResourceRegistry.getAll()) {
            items.add(type.getCanonicalItemId());
            items.addAll(type.getEquivalents().keySet());
        }

        Map<String, TradingViewModel.ItemQuote> quotes = new HashMap<>();
        for (ResourceId item : items) {
            String id = TownStockService.idFor(item);
            if (id != null && !id.equals(currencyId) && GlobalMarket.get().isListed(id)) {
                MarketQuote quote = TownMarket.quote(town, id, TownStockService.unitValue(item));
                quotes.put(item.toString(), new TradingViewModel.ItemQuote(id, quote,
                        OFFER_PRICE_FORMAT.get().format(quote.globalPrice()),
                        OFFER_PRICE_FORMAT.get().format(quote.townPrice())));
            }
        }
        return quotes;
    }

    private static void addResourceInfo(Map<String, TradingViewModel.TradingResourceInfo> infoMap,
            String id, String displayName, float stock, float cap, float price,
            String currencyName, Town town, ResourceId currencyItem) {

        // Logic:
        // "Buy" means Player buys from Town. Town needs Stock > 0.
        // "Sell" means Player sells to Town. Town needs Space < Cap AND Money >= Price.

        boolean canBuy = stock > 0;
        boolean canSell = stock < cap;

        float townCurrency = town.getResourceCount(TownStockService.idFor(currencyItem));
        if (townCurrency < price)
            canSell = false; // Town cant afford to pay player

        String statusText = "Available";
        if (stock <= 0)
            statusText = "Out of Stock";
        else if (stock >= cap)
            statusText = "Storage Full";
        else if (townCurrency < price)
            statusText = "Town Broke";

        String stockDisplay = STOCK_FORMAT.get().format(stock) + " / " + STOCK_FORMAT.get().format(cap);
        String priceDisplay = PRICE_FORMAT.get().format(price) + " " + currencyName;

        String tooltip = String.format("Stock: %.0f\nCap: %.0f\nPrice: %.2f %s\nStatus: %s",
                stock, cap, price, currencyName, statusText);

        infoMap.put(id, new TradingViewModel.TradingResourceInfo(
                id,
                displayName,
                stockDisplay,
                stock,
                cap,
                price,
                priceDisplay,
                canBuy,
                canSell,
                statusText,
                tooltip));
    }
}
