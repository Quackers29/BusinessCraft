package com.quackers29.businesscraft.forge.platform;

import com.quackers29.businesscraft.forge.ForgeBootstrap;
import com.quackers29.businesscraft.api.SlotBasedStorageAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.items.ItemStackHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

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
    void theBufferHandlerIsALiveViewThatOnlyLetsItemsOut() {
        Slots slots = new Slots();
        ItemStackHandler buffer = (ItemStackHandler) helper.createBufferHandler(slots);

        ItemStack offered = new ItemStack(Items.BREAD, 4);
        assertEquals(4, ((ItemStack) helper.insertItem(buffer, 0, offered, false)).getCount());
        assertFalse(buffer.isItemValid(0, offered));

        slots.stacks[0] = new ItemStack(Items.BREAD, 4);
        assertEquals(2, helper.getSlots(buffer));
        assertEquals(4, buffer.getStackInSlot(0).getCount());
        assertEquals(3, ((ItemStack) helper.extractItem(buffer, 0, 3, true)).getCount());
        assertEquals(0, slots.changes, "simulating changes nothing");
        assertEquals(3, ((ItemStack) helper.extractItem(buffer, 0, 3, false)).getCount());
        assertEquals(1, slots.changes);
        assertEquals(1, slots.stacks[0].getCount());
    }

    /** A partial shift-click writes the live stack back, because the slot's setChanged is a dead end on Forge. */
    @Test
    void aWithdrawalSlotWriteReachesTheBackingSlots() {
        Slots slots = new Slots();
        slots.stacks[0] = new ItemStack(Items.BREAD, 4);
        Slot slot = (Slot) helper.createWithdrawalOnlySlot(helper.createBufferHandler(slots), 0, 0, 0);

        ItemStack live = slot.getItem();
        live.shrink(1);
        slot.set(live);

        assertTrue(slots.changes > 0);
        assertEquals(3, slots.stacks[0].getCount());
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
    void foreignObjectsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> helper.getSlots("not a handler"));
        ItemStack stack = new ItemStack(Items.BREAD);
        assertEquals(stack, helper.insertItem("not a handler", 0, stack, false));
    }

    /** Array-backed slots behind the buffer handler. */
    private static final class Slots implements SlotBasedStorageAccess {
        final ItemStack[] stacks = {ItemStack.EMPTY, ItemStack.EMPTY};
        int changes;

        @Override
        public int getSlotCount() {
            return stacks.length;
        }

        @Override
        public ItemStack getStack(int slot) {
            return stacks[slot];
        }

        @Override
        public void setStack(int slot, ItemStack stack) {
            stacks[slot] = stack.copy();
            changes++;
        }

        @Override
        public void contentsChanged() {
            changes++;
        }
    }
}
