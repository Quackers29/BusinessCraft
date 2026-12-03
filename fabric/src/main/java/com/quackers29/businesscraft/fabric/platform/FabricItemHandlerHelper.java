package com.quackers29.businesscraft.fabric.platform;

import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.api.SlotBasedStorageAccess;
import com.quackers29.businesscraft.util.VanillaContainerHandlers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;


/**
 * Fabric implementation of ItemHandlerHelper
 * Uses vanilla SimpleContainer instead of Forge's ItemStackHandler
 */
public class FabricItemHandlerHelper implements ItemHandlerHelper {
    @Override
    public Object createItemStackHandler(int size) {
        return new SimpleContainer(size);
    }

    @Override
    public int getSlots(Object itemHandler) {
        if (itemHandler instanceof Container container) {
            return container.getContainerSize();
        }
        return 0;
    }

    @Override
    public void setStackInSlot(Object itemHandler, int slot, Object stack) {
        if (itemHandler instanceof Container container && stack instanceof ItemStack itemStack) {
            container.setItem(slot, itemStack);
        }
    }

    @Override
    public Object getStackInSlot(Object itemHandler, int slot) {
        if (itemHandler instanceof Container container) {
            return container.getItem(slot);
        }
        return ItemStack.EMPTY;
    }

    @Override
    public Object createWithdrawalOnlySlot(Object itemHandler, int index, int x, int y) {
        if (itemHandler instanceof Container container) {
            return new net.minecraft.world.inventory.Slot(container, index, x, y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            };
        }
        return null;
    }

    @Override
    public Object createBufferHandler(SlotBasedStorageAccess storage) {
        return VanillaContainerHandlers.bufferView(storage);
    }

    @Override
    public Object createFilteredItemStackHandler(int size, java.util.function.Predicate<ItemStack> accepts,
            Runnable onContentsChanged) {
        return VanillaContainerHandlers.filtered(size, accepts, onContentsChanged);
    }

    @Override
    public Object serializeNBT(Object itemHandler) {
        if (itemHandler instanceof Container container) {
            return VanillaContainerHandlers.serialize(container);
        }
        return new CompoundTag();
    }

    @Override
    public void deserializeNBT(Object itemHandler, Object nbt) {
        if (itemHandler instanceof Container container && nbt instanceof CompoundTag tag) {
            VanillaContainerHandlers.deserialize(container, tag);
        }
    }

    @Override
    public Object extractItem(Object itemHandler, int slot, int amount, boolean simulate) {
        if (itemHandler instanceof Container container) {
            return VanillaContainerHandlers.extract(container, slot, amount, simulate);
        }
        return ItemStack.EMPTY;
    }

    @Override
    public Object insertItem(Object itemHandler, int slot, Object stack, boolean simulate) {
        if (itemHandler instanceof Container container && stack instanceof ItemStack itemStack) {
            return VanillaContainerHandlers.insert(container, slot, itemStack, simulate);
        }
        return stack;
    }

    @Override
    public Object createSlot(Object itemHandler, int index, int x, int y) {
        if (itemHandler instanceof Container container) {
            return new net.minecraft.world.inventory.Slot(container, index, x, y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return container.canPlaceItem(index, stack);
                }
            };
        }
        return null;
    }
}
