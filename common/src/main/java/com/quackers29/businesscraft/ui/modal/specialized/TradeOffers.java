package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.economy.TradePricing;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;

/**
 * What the trade screen says about a sale or purchase before it is sent, worked out from the
 * server's view-model. The server checks and prices the trade again.
 *
 * @see BCModalInventoryScreen
 */
final class TradeOffers {
    static final String LOADING = "Loading prices...";
    static final String LIMIT_REACHED = "Daily limit reached";

    private TradeOffers() {
    }

    /**
     * @param headline the amount line
     * @param detail   a second line: the town's stock, or why the trade cannot go ahead
     * @param allowed  whether the button is enabled
     */
    record Preview(String headline, String detail, boolean allowed) {
    }

    static Preview sale(TradingViewModel vm, String itemId, int count, boolean plainStack) {
        if (vm == null) {
            return new Preview(LOADING, "", false);
        }
        if (itemId == null || count <= 0) {
            return new Preview("Add items to sell", "", false);
        }
        if (itemId.equals(vm.getDesk().currencyItemId())) {
            return new Preview("Not bought", "This is the currency", false);
        }
        if (!plainStack) {
            return new Preview("Not bought", "Damaged or tagged item", false);
        }
        TradingViewModel.ItemQuote quote = vm.getQuote(itemId);
        float price = quote == null ? vm.getDesk().unquotedPrice() : quote.pricePerItem();
        TradingViewModel.TradingResourceInfo info = quote == null ? null : vm.getResourceInfo().get(quote.resourceId());
        String stock = info == null ? "Town has none" : "Town stock: " + info.stockDisplay();
        int payment = TradePricing.saleValue(count, price, vm.getDesk().salePayoutCap(), Integer.MAX_VALUE);
        if (payment <= 0) {
            return new Preview("Pays nothing",
                    vm.getDesk().salePayoutCap() <= 0 ? "Town cannot pay" : "Sell more at once", false);
        }
        String headline = "Earn: " + payment + " " + vm.getCurrencyName();
        if (vm.getAllowance().exhausted()) {
            return new Preview(headline, LIMIT_REACHED, false);
        }
        return new Preview(headline, stock, true);
    }

    /**
     * @param offer       the selected offer, or null
     * @param funds       currency items the player carries
     */
    static Preview purchase(TradingViewModel vm, TradingViewModel.BuyOffer offer, int count, int funds) {
        if (vm == null) {
            return new Preview(LOADING, "", false);
        }
        if (offer == null) {
            return new Preview("Pick an item", "", false);
        }
        int cost = TradePricing.purchaseCost(count, offer.pricePerItem());
        if (cost < 0) {
            return new Preview("Not for sale", "", false);
        }
        String headline = "Cost: " + cost + " " + vm.getCurrencyName();
        if (vm.getAllowance().exhausted()) {
            return new Preview(headline, LIMIT_REACHED, false);
        }
        if (offer.available() < count) {
            return new Preview(headline, "Only " + offer.available() + " in stock", false);
        }
        if (funds < cost) {
            return new Preview(headline, "You have " + funds, false);
        }
        return new Preview(headline, offer.displayName() + " x" + count, true);
    }
}
