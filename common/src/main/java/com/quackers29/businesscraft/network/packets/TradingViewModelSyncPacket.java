package com.quackers29.businesscraft.network.packets;

import com.quackers29.businesscraft.economy.MarketQuote;
import com.quackers29.businesscraft.economy.TradeSpread;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import com.quackers29.businesscraft.data.cache.TownDataCacheManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Packet to sync TradingViewModel from server to client.
 */
public class TradingViewModelSyncPacket implements BCPacket {

    private final TradingViewModel viewModel;

    public TradingViewModelSyncPacket(TradingViewModel viewModel) {
        this.viewModel = viewModel;
    }

    public TradingViewModelSyncPacket(FriendlyByteBuf buf) {
        // Read currency name
        String currencyName = buf.readUtf();
        String lastUpdated = buf.readUtf();

        // Read map size (bounded)
        int size = ServerPacketGuards.readBoundedSize(buf);
        Map<String, TradingViewModel.TradingResourceInfo> map = new HashMap<>(size);

        for (int i = 0; i < size; i++) {
            String id = buf.readUtf();
            String displayName = buf.readUtf();
            String stockDisplay = buf.readUtf();
            float currentStock = buf.readFloat();
            float maxStock = buf.readFloat();
            float pricePerUnit = buf.readFloat();
            String priceDisplay = buf.readUtf();
            boolean canBuy = buf.readBoolean();
            boolean canSell = buf.readBoolean();
            String statusText = buf.readUtf();
            String tooltipText = buf.readUtf();

            map.put(id, new TradingViewModel.TradingResourceInfo(
                    id, displayName, stockDisplay, currentStock, maxStock,
                    pricePerUnit, priceDisplay, canBuy, canSell, statusText, tooltipText));
        }

        int quoteCount = ServerPacketGuards.readBoundedSize(buf);
        Map<String, TradingViewModel.ItemQuote> quotes = new HashMap<>(quoteCount);
        for (int i = 0; i < quoteCount; i++) {
            quotes.put(buf.readUtf(), readQuote(buf));
        }

        String townName = buf.readUtf();
        String currencyItemId = buf.readUtf();
        int salePayoutCap = buf.readInt();
        int offerCount = ServerPacketGuards.readBoundedSize(buf);
        List<TradingViewModel.BuyOffer> offers = new ArrayList<>(offerCount);
        for (int i = 0; i < offerCount; i++) {
            offers.add(new TradingViewModel.BuyOffer(buf.readUtf(), buf.readUtf(), readQuote(buf),
                    buf.readInt()));
        }
        TradingViewModel.Allowance allowance =
                new TradingViewModel.Allowance(buf.readInt(), buf.readInt(), buf.readUtf());

        this.viewModel = new TradingViewModel(map, quotes, currencyName, lastUpdated,
                new TradingViewModel.Desk(townName, currencyItemId, salePayoutCap, offers),
                allowance, new TradeSpread(buf.readDouble(), buf.readDouble()));
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(viewModel.getCurrencyName());
        buf.writeUtf(viewModel.getLastUpdatedText());

        Map<String, TradingViewModel.TradingResourceInfo> map = viewModel.getResourceInfo();
        buf.writeInt(map.size());

        for (TradingViewModel.TradingResourceInfo info : map.values()) {
            buf.writeUtf(info.resourceId());
            buf.writeUtf(info.displayName());
            buf.writeUtf(info.stockDisplay());
            buf.writeFloat(info.currentStock());
            buf.writeFloat(info.maxStock());
            buf.writeFloat(info.pricePerUnit());
            buf.writeUtf(info.priceDisplay());
            buf.writeBoolean(info.canBuy());
            buf.writeBoolean(info.canSell());
            buf.writeUtf(info.statusText());
            buf.writeUtf(info.tooltipText());
        }

        buf.writeInt(viewModel.getItemQuotes().size());
        viewModel.getItemQuotes().forEach((itemId, quote) -> {
            buf.writeUtf(itemId);
            writeQuote(buf, quote);
        });

        TradingViewModel.Desk desk = viewModel.getDesk();
        buf.writeUtf(desk.townName());
        buf.writeUtf(desk.currencyItemId());
        buf.writeInt(desk.salePayoutCap());
        buf.writeInt(desk.offers().size());
        for (TradingViewModel.BuyOffer offer : desk.offers()) {
            buf.writeUtf(offer.itemId());
            buf.writeUtf(offer.displayName());
            writeQuote(buf, offer.quote());
            buf.writeInt(offer.available());
        }

        buf.writeInt(viewModel.getAllowance().limit());
        buf.writeInt(viewModel.getAllowance().used());
        buf.writeUtf(viewModel.getAllowance().text());
        buf.writeDouble(viewModel.getSpread().playerPays());
        buf.writeDouble(viewModel.getSpread().playerReceives());
    }

    private static void writeQuote(FriendlyByteBuf buf, TradingViewModel.ItemQuote quote) {
        buf.writeUtf(quote.resourceId());
        MarketQuote market = quote.market();
        buf.writeDouble(market.basePrice());
        buf.writeDouble(market.playerOffset());
        buf.writeDouble(market.stock());
        buf.writeDouble(market.cap());
        buf.writeDouble(market.targetLow());
        buf.writeDouble(market.targetHigh());
        buf.writeDouble(market.unitsPerItem());
        buf.writeUtf(quote.globalDisplay());
        buf.writeUtf(quote.townDisplay());
    }

    private static TradingViewModel.ItemQuote readQuote(FriendlyByteBuf buf) {
        return new TradingViewModel.ItemQuote(buf.readUtf(),
                new MarketQuote(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        buf.readDouble(), buf.readDouble(), buf.readDouble()),
                buf.readUtf(), buf.readUtf());
    }

    public static void encode(TradingViewModelSyncPacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }

    public static TradingViewModelSyncPacket decode(FriendlyByteBuf buf) {
        return new TradingViewModelSyncPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            TownDataCacheManager.updateTradingViewModel(viewModel);
        });
    }

    public TradingViewModel getViewModel() {
        return viewModel;
    }
}
