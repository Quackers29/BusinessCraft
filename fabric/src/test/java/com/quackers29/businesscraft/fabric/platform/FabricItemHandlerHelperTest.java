package com.quackers29.businesscraft.fabric.platform;

import com.quackers29.businesscraft.fabric.FabricTestBootstrap;
import com.quackers29.businesscraft.api.SlotBasedStorageAccess;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FabricItemHandlerHelperTest {
    private final FabricItemHandlerHelper helper = new FabricItemHandlerHelper();

    @BeforeAll
    static void boot() {
        FabricTestBootstrap.init();
    }

    @Test
    void theBufferHandlerIsALiveViewThatOnlyLetsItemsOut() {
        Slots slots = new Slots();
        Container buffer = (Container) helper.createBufferHandler(slots);
        ItemStack offered = new ItemStack(Items.BREAD, 4);

        assertEquals(4, ((ItemStack) helper.insertItem(buffer, 0, offered, false)).getCount());
        slots.stacks[0] = offered.copy();
        assertEquals(4, buffer.getItem(0).getCount());
        assertEquals(3, ((ItemStack) helper.extractItem(buffer, 0, 3, false)).getCount());
        assertEquals(1, slots.stacks[0].getCount());
        assertEquals(1, slots.changes);
        buffer.clearContent();
        assertTrue(buffer.isEmpty());
    }

    @Test
    void contentsSurviveSerialization() {
        Object first = helper.createItemStackHandler(3);
        helper.setStackInSlot(first, 2, new ItemStack(Items.EMERALD, 5));
        Object second = helper.createItemStackHandler(3);

        helper.deserializeNBT(second, helper.serializeNBT(first));

        assertEquals(5, ((ItemStack) helper.getStackInSlot(second, 2)).getCount());
    }

    @Test
    void slotsFollowTheContainersPlacementRules() {
        Object filtered = helper.createFilteredItemStackHandler(1, stack -> stack.is(Items.BREAD), () -> { });
        Slot slot = (Slot) helper.createSlot(filtered, 0, 0, 0);
        Slot withdrawal = (Slot) helper.createWithdrawalOnlySlot(filtered, 0, 0, 0);

        assertTrue(slot.mayPlace(new ItemStack(Items.BREAD)));
        assertFalse(slot.mayPlace(new ItemStack(Items.DIRT)));
        assertFalse(withdrawal.mayPlace(new ItemStack(Items.BREAD)));
        assertNull(helper.createSlot("not a handler", 0, 0, 0));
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
