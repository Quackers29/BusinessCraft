package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.data.codec.MarketCodec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import com.quackers29.businesscraft.api.PlatformAccess;

/**
 * Persists GlobalMarket data.
 * MUST only be attached to the Overworld (or primary server level) to ensure
 * singleton consistency.
 */
public class MarketSavedData extends SavedData {
    public static final String NAME = PlatformAccess.getPlatform().getModId() + "_global_market";

    private final GlobalMarket market;
    private final MarketPriceHistory history;

    public MarketSavedData() {
        this.market = GlobalMarket.get();
        this.history = MarketPriceHistory.get();
        this.market.setDirtyCallback(this::setDirty);
        this.history.setDirtyCallback(this::setDirty);
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        MarketCodec.write(market, history, tag);
        return tag;
    }

    public void loadFromNbt(CompoundTag tag) {
        MarketCodec.read(market, history, tag);
    }

    public static MarketSavedData create() {
        GlobalMarket.get().reset();
        MarketPriceHistory.get().reset();
        return new MarketSavedData();
    }

    public static MarketSavedData load(CompoundTag tag) {
        MarketSavedData data = new MarketSavedData();
        data.loadFromNbt(tag);
        return data;
    }
}
