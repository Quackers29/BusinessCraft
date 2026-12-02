package com.quackers29.businesscraft.entity;

import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TouristOfferStoreTest {
    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void usedUpTradeStaysUsedUpAfterAReload() {
        MerchantOffers offers = new MerchantOffers();
        ItemStack ticket = new ItemStack(Items.PAPER);
        ticket.getOrCreateTag().putString("note", "ticket");
        MerchantOffer oneUse = new MerchantOffer(new ItemStack(Items.BREAD, 6), ticket, 1, 0, 0f);
        oneUse.increaseUses();
        offers.add(oneUse);
        CompoundTag saved = new CompoundTag();

        TouristOfferStore.write(saved, offers);
        MerchantOffers loaded = TouristOfferStore.read(saved);

        assertEquals(1, loaded.size());
        assertTrue(loaded.get(0).isOutOfStock());
        assertEquals("ticket", loaded.get(0).getResult().getTag().getString("note"));
    }

    @Test
    void aTouristSavedWithoutOffersHasNone() {
        assertNull(TouristOfferStore.read(new CompoundTag()));
    }
}
