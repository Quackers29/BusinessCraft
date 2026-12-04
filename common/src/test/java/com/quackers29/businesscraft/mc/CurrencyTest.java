package com.quackers29.businesscraft.mc;

import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.testutil.VanillaRegistryExtension;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The currency is whatever items.csv's money row maps to, with emerald as the fallback. */
@ExtendWith(VanillaRegistryExtension.class)
class CurrencyTest {

    private Map<String, ResourceType> savedResources;

    @BeforeEach
    void saveRegistry() {
        savedResources = RegistryFields.get(ResourceRegistry.class, "RESOURCES");
    }

    @AfterEach
    void restoreRegistry() {
        RegistryFields.set(ResourceRegistry.class, "RESOURCES", savedResources);
    }

    private static void moneyIs(String canonicalItem) {
        Map<String, ResourceType> resources = new HashMap<>();
        if (canonicalItem != null) {
            ResourceType money = new ResourceType(Currency.MONEY, ResourceId.parse(canonicalItem));
            money.getEquivalents().put(ResourceId.parse(canonicalItem), 1f);
            resources.put(Currency.MONEY, money);
        }
        RegistryFields.set(ResourceRegistry.class, "RESOURCES", resources);
    }

    @Test
    void defaultsToEmeraldsInTheMoneyLedger() {
        moneyIs("minecraft:emerald");

        assertEquals(ResourceId.EMERALD, Currency.itemId());
        assertSame(Items.EMERALD, Currency.item());
        assertEquals("money", Currency.ledgerId());
        assertEquals(1f, Currency.unitValue());
        assertEquals("Emerald", Currency.name());
    }

    @Test
    void followsTheMoneyRowOfItemsCsv() {
        moneyIs("minecraft:gold_ingot");

        assertSame(Items.GOLD_INGOT, Currency.item());
        assertEquals("money", Currency.ledgerId(), "treasury and escrow stay in the money ledger");
        ItemStack payout = Currency.stack(12);
        assertSame(Items.GOLD_INGOT, payout.getItem());
        assertEquals(12, payout.getCount());
        assertTrue(Currency.is(new ItemStack(Items.GOLD_INGOT)));
        assertFalse(Currency.is(new ItemStack(Items.EMERALD)));
        assertEquals("12 Gold Ingots", Currency.amount("12", 12));
        assertEquals("0.5 Gold Ingots/unit", Currency.perUnit("0.5"));
    }

    @Test
    void fallsBackToEmeraldWhenMoneyIsMissingOrUnknown() {
        moneyIs(null);
        assertSame(Items.EMERALD, Currency.item());

        moneyIs("minecraft:no_such_item");
        assertSame(Items.EMERALD, Currency.item());
        assertSame(Items.EMERALD, Currency.stack(3).getItem());
    }

    @Test
    void amountLabelsAreSingularOnlyForExactlyOne() {
        moneyIs("minecraft:emerald");

        assertEquals("1 Emerald", Currency.amount("1", 1));
        assertEquals("1.0 Emerald", Currency.amount("1.0", 1.0));
        assertEquals("0 Emeralds", Currency.amount("0", 0));
        assertEquals("12.5 Emeralds", Currency.amount("12.5", 12.5));
        assertEquals("1 Emerald", Currency.amount("1"));
        assertEquals("7 Emeralds", Currency.amount("7"));
        assertEquals("? Emeralds", Currency.amount("?"));
        assertEquals("3 Emeralds/unit", Currency.perUnit("3"));
    }

    @Test
    void pluralLeavesNamesEndingInSAlone() {
        assertEquals("Emeralds", Currency.plural("Emerald"));
        assertEquals("Glass", Currency.plural("Glass"));
        assertEquals("", Currency.plural(""));
    }

    @Test
    void aServerCurrencyIdWinsOverThisSidesItemsCsv() {
        moneyIs("minecraft:emerald"); // this side's own items.csv

        assertSame(Items.GOLD_INGOT, Currency.itemOrDefault("minecraft:gold_ingot"));
        assertEquals("12 Gold Ingots", Currency.amount("12", Items.GOLD_INGOT));
        assertEquals("1 Gold Ingot", Currency.amount("1", Items.GOLD_INGOT));
    }

    @Test
    void aMissingOrUnknownServerCurrencyIdFallsBackToThisSide() {
        moneyIs("minecraft:emerald");

        assertSame(Items.EMERALD, Currency.itemOrDefault(null));
        assertSame(Items.EMERALD, Currency.itemOrDefault(""));
        assertSame(Items.EMERALD, Currency.itemOrDefault("not an id!"));
        assertSame(Items.EMERALD, Currency.itemOrDefault("minecraft:no_such_item"));
    }

    @Test
    void emptyOrNullStacksAreNotCurrency() {
        moneyIs("minecraft:emerald");
        assertFalse(Currency.is(ItemStack.EMPTY));
        assertFalse(Currency.is(null));
    }
}
