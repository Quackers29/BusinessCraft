package com.quackers29.businesscraft.data;

import com.quackers29.businesscraft.contract.Contract;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.data.codec.ContractCodec;
import com.quackers29.businesscraft.economy.GlobalMarket;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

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

    @Test
    void saveLoad_roundTripsEveryContractField() {
        UUID seller = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID winner = UUID.fromString("22222222-2222-2222-2222-222222222222");
        UUID courier = UUID.fromString("33333333-3333-3333-3333-333333333333");
        SellContract sell = new SellContract(seller, "Seller", 60_000, "wood", 32, 2.5f);
        sell.addBid(winner, "Winner", 90f);
        sell.setBidEscrow(winner, new SellContract.BidEscrow(90, 5));
        sell.setBuyerTownId(winner);
        sell.setWinningTown(winner, "Winner");
        sell.setAcceptedBid(90f);
        sell.setDelivered(true);
        sell.setCourierId(courier);
        sell.setCourierReward(5f);
        sell.setCourierAcceptedTime(77L);
        sell.setDeliveredAmount(16);
        sell.setEscrowedCourierCost(5);
        sell.complete();
        ContractSavedData data = ContractSavedData.create();
        data.getContracts().add(sell);

        CompoundTag written = data.save(new CompoundTag());
        ContractSavedData loaded = ContractSavedData.load(written);

        assertEquals(1, loaded.getContracts().size());
        Contract contract = loaded.getContracts().get(0);
        assertInstanceOf(SellContract.class, contract);
        // Every written field reads back, so writing the loaded contract reproduces the tag
        assertEquals(ContractCodec.write(sell), ContractCodec.write(contract));
        SellContract again = (SellContract) contract;
        assertEquals("wood", again.getResourceId());
        assertEquals("Winner", again.getBidderName(winner));
        assertEquals(new SellContract.BidEscrow(90, 5), again.getBidEscrow(winner));
        assertEquals(16, again.getDeliveredAmount());
        assertEquals(5, again.getEscrowedCourierCost());
        assertTrue(again.isCompleted());
    }
}
