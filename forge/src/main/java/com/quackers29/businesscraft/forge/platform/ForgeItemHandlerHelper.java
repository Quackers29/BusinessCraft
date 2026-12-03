package com.quackers29.businesscraft.forge.platform;

import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.api.SlotBasedStorageAccess;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.NotNull;

/**
 * Forge implementation of ItemHandlerHelper
 */
public class ForgeItemHandlerHelper implements ItemHandlerHelper {
    @Override
    public Object createItemStackHandler(int size) {
        return new ItemStackHandler(size);
    }

    @Override
    public int getSlots(Object itemHandler) {
        if (itemHandler instanceof ItemStackHandler handler) {
            return handler.getSlots();
        }
        throw new IllegalArgumentException("Invalid item handler type");
    }

    @Override
    public void setStackInSlot(Object itemHandler, int slot, Object stack) {
        if (itemHandler instanceof ItemStackHandler handler &&
            stack instanceof net.minecraft.world.item.ItemStack itemStack) {
            handler.setStackInSlot(slot, itemStack);
        } else {
            throw new IllegalArgumentException("Invalid item handler or stack type");
        }
    }

    @Override
    public Object getStackInSlot(Object itemHandler, int slot) {
        if (itemHandler instanceof ItemStackHandler handler) {
            return handler.getStackInSlot(slot);
        }
        throw new IllegalArgumentException("Invalid item handler type");
    }

    @Override
    public Object createSlot(Object itemHandler, int index, int x, int y) {
        if (itemHandler instanceof ItemStackHandler handler) {
            return new SlotItemHandler(handler, index, x, y);
        }
        throw new IllegalArgumentException("Invalid item handler type");
    }

    @Override
    public Object createWithdrawalOnlySlot(Object itemHandler, int index, int x, int y) {
        if (itemHandler instanceof ItemStackHandler handler) {
            return new WithdrawalOnlySlotItemHandler(handler, index, x, y);
        }
        throw new IllegalArgumentException("Invalid item handler type");
    }

    @Override
    public Object createBufferHandler(SlotBasedStorageAccess storage) {
        return new BufferViewHandler(storage);
    }

    @Override
    public Object createFilteredItemStackHandler(int size, java.util.function.Predicate<ItemStack> accepts,
            Runnable onContentsChanged) {
        return new ItemStackHandler(size) {
            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return accepts.test(stack);
            }

            @Override
            protected void onContentsChanged(int slot) {
                if (onContentsChanged != null) {
                    onContentsChanged.run();
                }
            }
        };
    }

    @Override
    public Object serializeNBT(Object itemHandler) {
        if (itemHandler instanceof ItemStackHandler handler) {
            return handler.serializeNBT();
        }
        throw new IllegalArgumentException("Invalid item handler type");
    }

    @Override
    public void deserializeNBT(Object itemHandler, Object nbt) {
        if (itemHandler instanceof ItemStackHandler handler && nbt instanceof CompoundTag tag) {
            handler.deserializeNBT(tag);
        } else {
            throw new IllegalArgumentException("Invalid item handler or NBT type");
        }
    }

    @Override
    public Object extractItem(Object itemHandler, int slot, int amount, boolean simulate) {
        if (amount > 0 && itemHandler instanceof net.minecraftforge.items.IItemHandler handler) {
            return handler.extractItem(slot, amount, simulate);
        }
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    @Override
    public Object insertItem(Object itemHandler, int slot, Object stack, boolean simulate) {
        if (itemHandler instanceof net.minecraftforge.items.IItemHandler handler &&
            stack instanceof net.minecraft.world.item.ItemStack itemStack) {
            return handler.insertItem(slot, itemStack, simulate);
        }
        return stack;
    }

    /**
     * Custom slot that only allows withdrawal, not placement (for buffer storage)
     */
    private static class WithdrawalOnlySlotItemHandler extends SlotItemHandler {
        public WithdrawalOnlySlotItemHandler(ItemStackHandler itemHandler, int index, int x, int y) {
            super(itemHandler, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false; // Users cannot place items in buffer slots
        }
    }

    /**
     * A live view of the town's claim buffer. Extraction only: insertion is refused. Extends
     * {@link ItemStackHandler} for the slot classes; the inherited stack list stays unused.
     */
    private static class BufferViewHandler extends ItemStackHandler {
        private final SlotBasedStorageAccess storage;

        BufferViewHandler(SlotBasedStorageAccess storage) {
            super(storage.getSlotCount());
            this.storage = storage;
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            validateSlotIndex(slot);
            return storage.getStack(slot);
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            validateSlotIndex(slot);
            storage.setStack(slot, stack);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return false;
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStack stored = getStackInSlot(slot);
            if (amount <= 0 || stored.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack remaining = stored.copy();
            ItemStack extracted = remaining.split(Math.min(amount, stored.getMaxStackSize()));
            if (!simulate) {
                storage.setStack(slot, remaining);
            }
            return extracted;
        }
    }
}
