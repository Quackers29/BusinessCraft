package com.quackers29.businesscraft.forge.platform;

import com.quackers29.businesscraft.forge.ForgeBootstrap;
import com.quackers29.businesscraft.town.data.SlotBasedStorage;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.items.ItemStackHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForgeItemHandlerHelperTest {
    private final ForgeItemHandlerHelper helper = new ForgeItemHandlerHelper();

    @BeforeAll
    static void boot() {
        ForgeBootstrap.init();
    }

    @Test
    void theBufferHandlerOnlyLetsItemsOutAndReportsExtraction() {
        AtomicInteger changes = new AtomicInteger();
        ItemStackHandler buffer = (ItemStackHandler) helper.createCustomItemStackHandler(2, changes::incrementAndGet);

        ItemStack offered = new ItemStack(Items.BREAD, 4);
        assertEquals(4, ((ItemStack) helper.insertItem(buffer, 0, offered, false)).getCount());
        assertFalse(buffer.isItemValid(0, offered));

        buffer.setStackInSlot(0, new ItemStack(Items.BREAD, 4));
        assertEquals(1, changes.get(), "hopper extraction through the container writes slots, which must be reported");
        changes.set(0);
        assertEquals(3, ((ItemStack) helper.extractItem(buffer, 0, 3, true)).getCount());
        assertEquals(0, changes.get(), "simulating changes nothing");
        helper.extractItem(buffer, 0, 3, false);
        assertTrue(changes.get() > 0);
        assertEquals(1, buffer.getStackInSlot(0).getCount());
    }

    @Test
    void theFilteredHandlerRefusesWhatTheFilterRefuses() {
        Object filtered = helper.createFilteredItemStackHandler(1, stack -> stack.is(Items.BREAD), () -> { });

        assertEquals(1, ((ItemStack) helper.insertItem(filtered, 0, new ItemStack(Items.DIRT), false)).getCount());
        assertTrue(((ItemStack) helper.insertItem(filtered, 0, new ItemStack(Items.BREAD), false)).isEmpty());
    }

    @Test
    void contentsSurviveSerialization() {
        Object first = helper.createItemStackHandler(3);
        helper.setStackInSlot(first, 2, new ItemStack(Items.EMERALD, 5));
        Object second = helper.createItemStackHandler(3);

        helper.deserializeNBT(second, helper.serializeNBT(first));

        assertEquals(3, helper.getSlots(second));
        assertEquals(5, ((ItemStack) helper.getStackInSlot(second, 2)).getCount());
    }

    @Test
    void withdrawalSlotsRefusePlacement() {
        Object handler = helper.createItemStackHandler(1);
        Slot slot = (Slot) helper.createWithdrawalOnlySlot(handler, 0, 0, 0);

        assertFalse(slot.mayPlace(new ItemStack(Items.BREAD)));
    }

    @Test
    void theStorageWrapperReadsAndWritesTheBackingStorage() {
        SlotBasedStorage storage = new SlotBasedStorage(2);
        ItemStackHandler wrapper = (ItemStackHandler) helper.createStorageWrapper(storage);

        ItemStack remainder = wrapper.insertItem(0, new ItemStack(Items.BREAD, 70), false);
        assertEquals(6, remainder.getCount());
        assertEquals(64, storage.getSlot(0).getCount());

        assertEquals(10, wrapper.extractItem(0, 10, false).getCount());
        assertEquals(54, storage.getSlot(0).getCount());
    }

    @Test
    void foreignObjectsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> helper.getSlots("not a handler"));
        ItemStack stack = new ItemStack(Items.BREAD);
        assertEquals(stack, helper.insertItem("not a handler", 0, stack, false));
    }
}
