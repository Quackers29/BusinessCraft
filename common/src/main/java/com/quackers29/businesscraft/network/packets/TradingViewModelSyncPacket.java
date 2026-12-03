package com.quackers29.businesscraft.network.packets;

import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import com.quackers29.businesscraft.ui.managers.TownDataCacheManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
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
            quotes.put(buf.readUtf(), new TradingViewModel.ItemQuote(buf.readUtf(), buf.readFloat()));
        }

        this.viewModel = new TradingViewModel(map, quotes, currencyName, lastUpdated);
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
            buf.writeUtf(quote.resourceId());
            buf.writeFloat(quote.pricePerItem());
        });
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
