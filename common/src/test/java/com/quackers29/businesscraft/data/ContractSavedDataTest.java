package com.quackers29.businesscraft.data;

import com.quackers29.businesscraft.economy.GlobalMarket;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: contract data overwrote the market with stale prices on load. */
class ContractSavedDataTest {

    @AfterEach
    void reset() {
        GlobalMarket.get().reset();
    }

    @Test
    void loadingContracts_leavesTheGlobalMarketAlone() {
        GlobalMarket.get().setPrice("wood", 3f);
        CompoundTag prices = new CompoundTag();
        prices.putFloat("wood", 9f);
        CompoundTag tag = new CompoundTag();
        tag.put("marketPrices", prices);

        ContractSavedData.load(tag);

        assertEquals(3f, GlobalMarket.get().getPrice("wood"));
    }
}
