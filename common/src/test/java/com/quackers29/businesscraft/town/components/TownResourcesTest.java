package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.data.codec.TownCodec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-007: Resource Storage Operations (Test + Docs Loop).
 *
 * The ledger is keyed by logical resource id, so no Minecraft registry is needed here. Item
 * conversion is covered by TownStockServiceTest.
 *
 * Documentation: vault/Town/Resources/Resource Storage Operations.md
 */
class TownResourcesTest {

    private TownResources resources;
    private TownEconomyComponent economy;

    @BeforeEach
    void setUp() {
        resources = new TownResources();
        economy = new TownEconomyComponent();
    }

    // --- null guards ---

    @Test
    void addResource_nullId_ignored() {
        resources.addResource(null, 100);
        assertEquals(0, resources.getResourceCount(null));
    }

    @Test
    void consumeResource_nullIdOrNonPositive_returnsFalse() {
            assertFalse(resources.consumeResource(null, 1));
        assertFalse(resources.consumeResource(null, 0));
        assertFalse(resources.consumeResource(null, -3));
    }

    // --- TownEconomyComponent population (pure int logic, no resources, no Item, no registry) ---

    @Test
    void economyComponent_population_setAndRemove() {
        economy.setPopulation(25);
        assertEquals(25, economy.getPopulation());

        economy.removePopulation(7);
        // 25 >= 7 -> 18
        assertEquals(18, economy.getPopulation());

        economy.removePopulation(100);
        // insufficient -> no change
        assertEquals(18, economy.getPopulation());

        economy.setPopulation(0);
        assertEquals(0, economy.getPopulation());

        economy.setPopulation(-3); // guard
        assertEquals(0, economy.getPopulation());
    }

    @Test
    void economyComponent_getPopulation_defaultsToZero() {
        // fresh component has 0 (from field init, load would override)
        assertEquals(0, economy.getPopulation());
    }

    // --- addResource positive / accumulate / zero / overflow (core mutation rules) ---

    @Test
    void addResource_positive_incrementsCount() {
        resources.addResource("money", 5);
        assertEquals(5, resources.getResourceCount("money"));
    }

    @Test
    void addResource_positive_accumulatesAcrossCalls() {
        resources.addResource("money", 3);
        resources.addResource("money", 4);
        // 3 + 4 = 7
        assertEquals(7, resources.getResourceCount("money"));
    }

    @Test
    void addResource_countZero_isNoop() {
        resources.addResource("minecraft:diamond", 2);
        resources.addResource("minecraft:diamond", 0);
        // still 2; 0 is early return before any map write or logging
        assertEquals(2, resources.getResourceCount("minecraft:diamond"));
    }

    @Test
    void addResource_overflow_capsAtLongMax() {
        // Hand-computed: start near MAX so second add triggers addExact overflow path
        long nearMax = Long.MAX_VALUE - 5;
        resources.addResource("food", nearMax);
        assertEquals(nearMax, resources.getResourceCount("food"));

        resources.addResource("food", 10);
        // nearMax + 10 would overflow -> catch ArithmeticException, store Long.MAX_VALUE
        assertEquals(Long.MAX_VALUE, resources.getResourceCount("food"));
    }

    // --- addResource negative (remove) paths: clamp, zero retention, no-op when absent ---

    @Test
    void addResource_negative_clampsAtZero_andRetainsZeroEntry() {
        resources.addResource("money", 7);
        resources.addResource("money", -10);
        // 7 + (-10) = -3 -> Math.max(0, -3) = 0; because pre-op >0, put(0) happens
        assertEquals(0, resources.getResourceCount("money"));

        Map<String, Long> all = resources.getAllResources();
        assertTrue(all.containsKey("money"));
        assertEquals(0L, all.get("money"));
    }

    @Test
    void addResource_negative_whenAlreadyZero_doesNotInsert_andNoPut() {
        // currentAmount==0 path: if (currentAmount > 0) false, so no put, no map entry created
        resources.addResource("money", -3);
        assertEquals(0, resources.getResourceCount("money"));
        assertFalse(resources.getAllResources().containsKey("money"));
    }

    @Test
    void addResource_negative_partialReduce() {
        resources.addResource("minecraft:diamond", 20);
        resources.addResource("minecraft:diamond", -7);
        // 20 -7 =13 >0 so stored
        assertEquals(13, resources.getResourceCount("minecraft:diamond"));
    }

    // --- consumeResource happy + failure paths (distinct from negative-add) ---

    @Test
    void consumeResource_sufficient_returnsTrue_andSubtractsExact() {
        resources.addResource("food", 10);
        boolean ok = resources.consumeResource("food", 4);
        assertTrue(ok);
        // 10 - 4 =6
        assertEquals(6, resources.getResourceCount("food"));
    }

    @Test
    void consumeResource_exactAmount_returnsTrue_leavesZeroInMap() {
        resources.addResource("money", 5);
        boolean ok = resources.consumeResource("money", 5);
        assertTrue(ok);
        assertEquals(0, resources.getResourceCount("money"));
        // consume does unconditional put(current - count) even when result==0
        assertTrue(resources.getAllResources().containsKey("money"));
    }

    @Test
    void consumeResource_insufficient_returnsFalse_noMutation() {
        resources.addResource("minecraft:diamond", 3);
        boolean ok = resources.consumeResource("minecraft:diamond", 10);
        assertFalse(ok);
        assertEquals(3, resources.getResourceCount("minecraft:diamond"));
    }

    @Test
    void consumeResource_nonPositive_returnsFalse_immediately() {
        resources.addResource("food", 5);
        assertFalse(resources.consumeResource("food", 0));
        assertFalse(resources.consumeResource("food", -2));
        assertEquals(5, resources.getResourceCount("food"));
    }

    // --- getAllResources view behavior ---

    @Test
    void getAllResources_returnsUnmodifiable_andReflectsLiveChanges() {
        resources.addResource("money", 1);
        Map<String, Long> view = resources.getAllResources();
        assertEquals(1, view.get("money"));

        resources.addResource("money", 2);
        // live wrapper: mutation visible through prior reference
        assertEquals(3, view.get("money"));

        // unmodifiable contract
        assertThrows(UnsupportedOperationException.class, () -> view.put("minecraft:diamond", 1L));
    }

    // --- NBT save/load roundtrips and sanitization ---

    @Test
    void saveLoad_roundtrip_preservesPositive_andZeroEntries() {
        resources.addResource("money", 42);
        resources.addResource("minecraft:diamond", 1);
        resources.addResource("food", 5);
        resources.addResource("food", -5); // zero it; entry retained with 0

        CompoundTag tag = new CompoundTag();
        TownCodec.writeResources(resources, tag);

        TownResources loaded = new TownResources();
        TownCodec.readResources(loaded, tag);

        assertEquals(42, loaded.getResourceCount("money"));
        assertEquals(1, loaded.getResourceCount("minecraft:diamond"));
        assertEquals(0, loaded.getResourceCount("food"));
        assertTrue(loaded.getAllResources().containsKey("food"));
    }

    @Test
    void load_sanitizesNegativeAmount_toZero() {
        CompoundTag tag = new CompoundTag();
        CompoundTag resTag = new CompoundTag();
        resTag.putLong("money", -99L);
        tag.put("resources", resTag);

        TownCodec.readResources(resources, tag);

        assertEquals(0, resources.getResourceCount("money"));
    }

    @Test
    void deposit_carriesFractionsAcrossSaveAndLoad() {
        resources.deposit("iron", 0.6);
        assertEquals(0, resources.getResourceCount("iron"));

        CompoundTag tag = new CompoundTag();
        TownCodec.writeResources(resources, tag);
        TownResources loaded = new TownResources();
        TownCodec.readResources(loaded, tag);
        loaded.deposit("iron", 0.6);

        assertEquals(1, loaded.getResourceCount("iron"));
    }

    // --- TownEconomyComponent delegation + combined save/load ---

    @Test
    void economyComponent_addResource_delegatesToInner_andGetResourcesExposesIt() {
        economy.addResource("money", 15);
        assertEquals(15, economy.getResourceCount("money"));
        assertEquals(15, economy.getResources().getResourceCount("money"));
    }

    @Test
    void economyComponent_saveLoad_roundtripsPopulation_andResourcesTogether() {
        economy.setPopulation(123);
        economy.addResource("money", 7);
        economy.addResource("food", 2);

        CompoundTag tag = new CompoundTag();
        TownCodec.writeEconomy(economy, tag);

        TownEconomyComponent loaded = new TownEconomyComponent();
        TownCodec.readEconomy(loaded, tag);

        assertEquals(123, loaded.getPopulation());
        assertEquals(7, loaded.getResourceCount("money"));
        assertEquals(2, loaded.getResourceCount("food"));
    }

    // --- pinning test for documented quirk (harmless, dead code) ---

    @Test
    void economyComponent_removePopulation_negativeIncreases_popQuirkPinned() {
        // QUIRK (pinned, see vault note Open questions): removePopulation only guards
        // "if (population >= amount)", which is true for negative amount. Then pop -= negative
        // acts as an add. This path is dead in prod (no call sites) but current behavior
        // is asserted here so a future change would be noticed.
        economy.setPopulation(10);
        economy.removePopulation(-3);
        // 10 >= -3 (true) ; 10 - (-3) = 13
        assertEquals(13, economy.getPopulation());
    }
}
