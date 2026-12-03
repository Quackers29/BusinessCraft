package com.quackers29.businesscraft.client;

import com.quackers29.businesscraft.mc.McIds;
import net.minecraft.world.item.Item;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.town.viewmodel.MarketViewModel;

public class ClientGlobalMarket {
    private static final ClientGlobalMarket INSTANCE = new ClientGlobalMarket();
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(ClientGlobalMarket.class);

    static {
        ClientStateReset.register("globalMarket", INSTANCE::reset);
    }

    private MarketViewModel marketViewModel;

    private ClientGlobalMarket() {
    }

    public static ClientGlobalMarket get() {
        return INSTANCE;
    }

    public void reset() {
        marketViewModel = null;
        LOGGER.info("ClientGlobalMarket reset - all cached market data cleared");
    }

    public void setMarketViewModel(MarketViewModel viewModel) {
        this.marketViewModel = viewModel;
        DebugConfig.debug(LOGGER, DebugConfig.GLOBAL_MARKET,
                "[CLIENT] Market view-model updated: {} items with prices",
                viewModel != null ? viewModel.getTotalPricedItems() : 0);
    }

    public float getPrice(Item item) {
        if (marketViewModel != null) {
            return marketViewModel.getPriceValue(McIds.id(item));
        }
        LOGGER.warn("[CLIENT] Market view-model not available, using fallback price");
        return 1.0f;
    }

    public MarketViewModel getMarketViewModel() {
        return marketViewModel;
    }
}
