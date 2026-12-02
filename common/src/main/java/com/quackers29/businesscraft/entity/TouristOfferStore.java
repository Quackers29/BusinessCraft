package com.quackers29.businesscraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.trading.MerchantOffers;
import org.jetbrains.annotations.Nullable;

/**
 * Saves a tourist's deals, including their use counts, so a chunk reload does not
 * restock one-use trades.
 */
final class TouristOfferStore {
    private static final String KEY = "TouristOffers";

    private TouristOfferStore() {
    }

    static void write(CompoundTag tag, @Nullable MerchantOffers offers) {
        if (offers != null) {
            tag.put(KEY, offers.createTag());
        }
    }

    @Nullable
    static MerchantOffers read(CompoundTag tag) {
        return tag.contains(KEY, Tag.TAG_COMPOUND) ? new MerchantOffers(tag.getCompound(KEY)) : null;
    }
}
