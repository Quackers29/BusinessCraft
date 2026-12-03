package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.data.TradeLimitSavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeLimitLedgerTest {
    private static final UUID ALICE = new UUID(1, 1);
    private static final UUID BOB = new UUID(2, 2);

    @Test
    void eachPlayerHasTheirOwnCountForTheDay() {
        TradeLimitLedger ledger = new TradeLimitLedger();
        ledger.record(ALICE, 3);
        ledger.record(ALICE, 3);

        assertFalse(ledger.canTrade(ALICE, 3, 2));
        assertTrue(ledger.canTrade(BOB, 3, 2));
        assertTrue(ledger.canTrade(ALICE, 4, 2), "a new day starts over");
        assertTrue(ledger.canTrade(ALICE, 3, 0), "0 means no limit");
    }

    @Test
    void olderDaysAreForgotten() {
        TradeLimitLedger ledger = new TradeLimitLedger();
        ledger.record(ALICE, 3);
        ledger.record(BOB, 4);

        assertEquals(1, ledger.entries().size());
    }

    @Test
    void aDayIsTwentyFourThousandGameTicks() {
        assertEquals(0, TradeLimitLedger.dayOf(23999));
        assertEquals(1, TradeLimitLedger.dayOf(24000));
    }

    @Test
    void countsSurviveASaveAndLoad() {
        CompoundTag stored = new CompoundTag();
        CompoundTag entry = new CompoundTag();
        entry.putUUID("player", ALICE);
        entry.putLong("day", 7);
        entry.putInt("trades", 5);
        ListTag players = new ListTag();
        players.add(entry);
        stored.put("players", players);

        assertEquals(stored, TradeLimitSavedData.load(stored).save(new CompoundTag()));
    }
}
