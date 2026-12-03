package com.quackers29.businesscraft.api;

import net.minecraft.world.item.ItemStack;

/** The slots behind a buffer handler. The handler holds nothing itself. */
public interface SlotBasedStorageAccess {
    int getSlotCount();

    /** The stored stack itself, not a copy; empty when there is nothing behind the slot. */
    ItemStack getStack(int slot);

    /** Stores a copy of {@code stack}. */
    void setStack(int slot, ItemStack stack);

    /** Reports that a stack returned by {@link #getStack} was modified in place. */
    void contentsChanged();
}
