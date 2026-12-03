package com.quackers29.businesscraft.testutil;

import com.quackers29.businesscraft.api.SlotBasedStorageAccess;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;

/** Array-backed slots for driving a loader's buffer handler without a town. */
public final class ArraySlots implements SlotBasedStorageAccess {
    public final ItemStack[] stacks;
    public int changes;

    public ArraySlots(int size) {
        stacks = new ItemStack[size];
        Arrays.fill(stacks, ItemStack.EMPTY);
    }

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
