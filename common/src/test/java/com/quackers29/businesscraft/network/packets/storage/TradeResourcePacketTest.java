package com.quackers29.businesscraft.network.packets.storage;

import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The trade only ever moves items that really sit in the server's trade slots. */
class TradeResourcePacketTest {
    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    private static Slot slot(SimpleContainer container, int index) {
        return new Slot(container, index, 0, 0);
    }

    private static Slot slotHolding(ItemStack stack) {
        SimpleContainer container = new SimpleContainer(1);
        container.setItem(0, stack);
        return slot(container, 0);
    }

    @Test
    void settleConsumesTheServerStack() {
        Slot input = slotHolding(new ItemStack(Items.BREAD, 10));

        TradeResourcePacket.Settlement result = TradeResourcePacket.settle(
                input, new ItemStack(Items.BREAD, 6), 2.0f, 1000, 1000);

        assertEquals(6, result.sold().getCount());
        assertEquals(12, result.payment());
        assertEquals(4, input.getItem().getCount());
    }

    @Test
    void settleRefusesItemsTheServerSlotDoesNotHold() {
        Slot empty = slotHolding(ItemStack.EMPTY);
        assertNull(TradeResourcePacket.settle(empty, new ItemStack(Items.DIAMOND, 64), 5.0f, 1000, 1000));

        Slot input = slotHolding(new ItemStack(Items.BREAD, 3));
        assertNull(TradeResourcePacket.settle(input, new ItemStack(Items.BREAD, 4), 5.0f, 1000, 1000));
        assertNull(TradeResourcePacket.settle(input, new ItemStack(Items.DIAMOND, 1), 5.0f, 1000, 1000));
        assertEquals(3, input.getItem().getCount());
    }

    @Test
    void settleRefusesTaggedStacks() {
        ItemStack named = new ItemStack(Items.BREAD, 3);
        named.getOrCreateTag().putString("contract", "x");
        Slot input = slotHolding(named);

        assertNull(TradeResourcePacket.settle(input, new ItemStack(Items.BREAD, 1), 1.0f, 100, 100));
        assertEquals(3, input.getItem().getCount());
    }

    @Test
    void paymentIsCappedAndNeverOverflows() {
        assertEquals(7, TradeResourcePacket.computePayment(10, 2.0f, 7, 100));
        assertEquals(5, TradeResourcePacket.computePayment(10, 2.0f, 100, 5));
        assertEquals(100, TradeResourcePacket.computePayment(64, 1.0e30f, Long.MAX_VALUE, 100));
        assertEquals(0, TradeResourcePacket.computePayment(64, Float.POSITIVE_INFINITY, 100, 100));
        assertEquals(0, TradeResourcePacket.computePayment(64, Float.NaN, 100, 100));
        assertEquals(0, TradeResourcePacket.computePayment(64, -1.0f, 100, 100));
        assertEquals(0, TradeResourcePacket.computePayment(1, 0.5f, 100, 100));
    }

    @Test
    void paymentFillsTheOutputSlotAndReturnsTheRest() {
        Slot output = slotHolding(new ItemStack(Items.EMERALD, 60));

        assertEquals(96, TradeResourcePacket.depositPayment(output, Items.EMERALD, 100));
        assertEquals(64, output.getItem().getCount());

        Slot occupied = slotHolding(new ItemStack(Items.DIRT, 1));
        assertEquals(10, TradeResourcePacket.depositPayment(occupied, Items.EMERALD, 10));
        assertTrue(occupied.getItem().is(Items.DIRT));
    }
}
