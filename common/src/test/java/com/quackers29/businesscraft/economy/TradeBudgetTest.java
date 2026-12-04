package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.data.TradeBudgetSavedData;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TradeBudgetTest {
    private static final UUID PLAYER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID TOWN = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID OTHER = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Test
    void theBudgetFollowsHowFullTheEmeraldStoreIs() {
        assertEquals(0, TradeBudget.daily(500, 0), "no capacity");
        assertEquals(0, TradeBudget.daily(0, 2000));
        assertEquals(0, TradeBudget.daily(31, 2000), "rounded down");
        assertEquals(16, TradeBudget.daily(500, 2000));
        assertEquals(63, TradeBudget.daily(1999, 2000));
        assertEquals(64, TradeBudget.daily(2000, 2000), "full");
        assertEquals(64, TradeBudget.daily(9000, 2000), "capped");
    }

    @Test
    void eachPlayerAndTownHasItsOwnBudgetThatResetsEachDay() {
        TradeBudgetLedger ledger = new TradeBudgetLedger();
        ledger.record(PLAYER, TOWN, 3, 20);
        ledger.record(PLAYER, TOWN, 3, 15);

        assertEquals(13, ledger.remaining(PLAYER, TOWN, 3, 48));
        assertEquals(0, ledger.remaining(PLAYER, TOWN, 3, 30), "a shrunken budget never goes negative");
        assertEquals(48, ledger.remaining(PLAYER, OTHER, 3, 48));
        assertEquals(48, ledger.remaining(OTHER, TOWN, 3, 48));
        assertEquals(48, ledger.remaining(PLAYER, TOWN, 4, 48));

        ledger.record(PLAYER, OTHER, 4, 1);
        assertEquals(1, ledger.entries().size(), "old days are dropped");
    }

    @Test
    void todaysTradingSurvivesASave() {
        CompoundTag entry = new CompoundTag();
        entry.putUUID("player", PLAYER);
        entry.putUUID("town", TOWN);
        entry.putLong("day", 7);
        entry.putInt("spent", 12);
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        list.add(entry);
        CompoundTag tag = new CompoundTag();
        tag.put("budgets", list);

        assertEquals(tag, TradeBudgetSavedData.load(tag).save(new CompoundTag()));
    }
}
