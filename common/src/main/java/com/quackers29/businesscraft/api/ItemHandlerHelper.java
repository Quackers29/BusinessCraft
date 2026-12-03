package com.quackers29.businesscraft.api;

public interface ItemHandlerHelper {
    Object createItemStackHandler(int size);

    int getSlots(Object itemHandler);

    void setStackInSlot(Object itemHandler, int slot, Object stack);

    Object getStackInSlot(Object itemHandler, int slot);

    Object createSlot(Object itemHandler, int index, int x, int y);

    Object createWithdrawalOnlySlot(Object itemHandler, int index, int x, int y);

    /** A live view of {@code storage} that automation and menus may take from but never insert into. */
    Object createBufferHandler(SlotBasedStorageAccess storage);

    /** A handler that takes insertions only when {@code accepts} allows the stack. */
    Object createFilteredItemStackHandler(int size,
            java.util.function.Predicate<net.minecraft.world.item.ItemStack> accepts, Runnable onContentsChanged);

    Object serializeNBT(Object itemHandler);

    void deserializeNBT(Object itemHandler, Object nbt);

    Object extractItem(Object itemHandler, int slot, int amount, boolean simulate);

    Object insertItem(Object itemHandler, int slot, Object stack, boolean simulate);
}
