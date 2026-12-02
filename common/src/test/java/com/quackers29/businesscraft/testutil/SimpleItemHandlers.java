package com.quackers29.businesscraft.testutil;

import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.api.SlotBasedStorageAccess;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/**
 * Minimal {@link ItemHandlerHelper} over vanilla {@link SimpleContainer}, the same shape the Fabric
 * shim uses, so common classes that own an item handler can be driven in tests.
 */
public final class SimpleItemHandlers implements ItemHandlerHelper {
    @Override
    public Object createItemStackHandler(int size) {
        return new SimpleContainer(size);
    }

    @Override
    public Object createCustomItemStackHandler(int size, Runnable onContentsChanged) {
        SimpleContainer container = new SimpleContainer(size);
        container.addListener(c -> onContentsChanged.run());
        return container;
    }

    @Override
    public Object createFilteredItemStackHandler(int size, java.util.function.Predicate<ItemStack> accepts,
            Runnable onContentsChanged) {
        return createCustomItemStackHandler(size, onContentsChanged);
    }

    @Override
    public int getSlots(Object itemHandler) {
        return ((SimpleContainer) itemHandler).getContainerSize();
    }

    @Override
    public void setStackInSlot(Object itemHandler, int slot, Object stack) {
        ((SimpleContainer) itemHandler).setItem(slot, (ItemStack) stack);
    }

    @Override
    public Object getStackInSlot(Object itemHandler, int slot) {
        return ((SimpleContainer) itemHandler).getItem(slot);
    }

    @Override
    public Object extractItem(Object itemHandler, int slot, int amount, boolean simulate) {
        SimpleContainer container = (SimpleContainer) itemHandler;
        if (simulate) {
            ItemStack copy = container.getItem(slot).copy();
            copy.setCount(Math.min(amount, copy.getCount()));
            return copy;
        }
        return container.removeItem(slot, amount);
    }

    @Override
    public Object insertItem(Object itemHandler, int slot, Object stack, boolean simulate) {
        return stack;
    }

    @Override
    public Object createSlot(Object itemHandler, int index, int x, int y) {
        return new net.minecraft.world.inventory.Slot((SimpleContainer) itemHandler, index, x, y);
    }

    @Override
    public Object createWithdrawalOnlySlot(Object itemHandler, int index, int x, int y) {
        return new net.minecraft.world.inventory.Slot((SimpleContainer) itemHandler, index, x, y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        };
    }

    @Override
    public Object createLazyOptional(Object itemHandler) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isItemHandlerCapability(Object capability) {
        return false;
    }

    @Override
    public Object getEmptyLazyOptional() {
        return null;
    }

    @Override
    public Object castLazyOptional(Object lazyOptional, Object capability) {
        return lazyOptional;
    }

    @Override
    public void invalidateLazyOptional(Object lazyOptional) {
    }

    @Override
    public Object serializeNBT(Object itemHandler) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deserializeNBT(Object itemHandler, Object nbt) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Object createStorageWrapper(SlotBasedStorageAccess storage) {
        throw new UnsupportedOperationException();
    }
}
