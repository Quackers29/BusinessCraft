package com.quackers29.businesscraft.util;

import com.quackers29.businesscraft.api.SlotBasedStorageAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

import java.util.function.Predicate;

/**
 * Item handlers built on vanilla containers, for loaders without a handler type of their own.
 * Their behaviour matches Forge's {@code ItemStackHandler}.
 */
public final class VanillaContainerHandlers {
    private VanillaContainerHandlers() {
    }

    /** A container that only accepts what {@code accepts} allows, reporting every change. */
    public static SimpleContainer filtered(int size, Predicate<ItemStack> accepts, Runnable onChanged) {
        SimpleContainer container = new SimpleContainer(size) {
            @Override
            public boolean canPlaceItem(int slot, ItemStack stack) {
                return accepts.test(stack);
            }

            @Override
            public boolean canAddItem(ItemStack stack) {
                return accepts.test(stack) && super.canAddItem(stack);
            }

            @Override
            public ItemStack addItem(ItemStack stack) {
                return accepts.test(stack) ? super.addItem(stack) : stack;
            }
        };
        if (onChanged != null) {
            container.addListener(c -> onChanged.run());
        }
        return container;
    }

    /**
     * A live view of {@code storage}, filled only by the mod itself: automation may take from it but
     * never insert. The container holds no stacks of its own.
     */
    public static SimpleContainer bufferView(SlotBasedStorageAccess storage) {
        return new SimpleContainer(storage.getSlotCount()) {
            @Override
            public ItemStack getItem(int slot) {
                return storage.getStack(slot);
            }

            @Override
            public void setItem(int slot, ItemStack stack) {
                storage.setStack(slot, stack);
            }

            @Override
            public ItemStack removeItem(int slot, int amount) {
                ItemStack stored = getItem(slot);
                if (stored.isEmpty() || amount <= 0) {
                    return ItemStack.EMPTY;
                }
                ItemStack removed = stored.split(amount);
                setItem(slot, stored);
                return removed;
            }

            @Override
            public ItemStack removeItemNoUpdate(int slot) {
                ItemStack stored = getItem(slot);
                setItem(slot, ItemStack.EMPTY);
                return stored;
            }

            @Override
            public boolean isEmpty() {
                for (int i = 0; i < getContainerSize(); i++) {
                    if (!getItem(i).isEmpty()) {
                        return false;
                    }
                }
                return true;
            }

            @Override
            public void clearContent() {
                for (int i = 0; i < getContainerSize(); i++) {
                    setItem(i, ItemStack.EMPTY);
                }
            }

            @Override
            public boolean canPlaceItem(int slot, ItemStack stack) {
                return false;
            }

            @Override
            public boolean canAddItem(ItemStack stack) {
                return false;
            }

            @Override
            public ItemStack addItem(ItemStack stack) {
                return stack;
            }

            @Override
            public void setChanged() {
                storage.contentsChanged();
            }
        };
    }

    public static CompoundTag serialize(Container container) {
        ListTag list = new ListTag();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putByte("Slot", (byte) i);
                ItemStackTags.save(stack, entry);
                list.add(entry);
            }
        }
        CompoundTag root = new CompoundTag();
        root.put("Items", list);
        root.putInt("Size", container.getContainerSize());
        return root;
    }

    /** Replaces the whole contents; slots absent from {@code tag} end up empty. */
    public static void deserialize(Container container, CompoundTag tag) {
        container.clearContent();
        ListTag list = tag.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            int slot = entry.getByte("Slot") & 255;
            if (slot < container.getContainerSize()) {
                container.setItem(slot, ItemStackTags.load(entry));
            }
        }
    }

    public static ItemStack extract(Container container, int slot, int amount, boolean simulate) {
        if (amount <= 0 || slot < 0 || slot >= container.getContainerSize()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = container.getItem(slot);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int taken = Math.min(amount, stack.getCount());
        ItemStack result = stack.copy();
        result.setCount(taken);
        if (!simulate) {
            container.removeItem(slot, taken);
        }
        return result;
    }

    /** @return the part of {@code stack} that did not fit */
    public static ItemStack insert(Container container, int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || slot < 0 || slot >= container.getContainerSize()
                || !container.canPlaceItem(slot, stack)) {
            return stack;
        }
        ItemStack existing = container.getItem(slot);
        if (!existing.isEmpty() && !ItemStackTags.isSameItemSameData(existing, stack)) {
            return stack;
        }
        int limit = Math.min(container.getMaxStackSize(), stack.getMaxStackSize());
        int inserted = Math.min(stack.getCount(), limit - existing.getCount());
        if (inserted <= 0) {
            return stack;
        }
        if (!simulate) {
            ItemStack updated = stack.copy();
            updated.setCount(existing.getCount() + inserted);
            container.setItem(slot, updated);
        }
        if (inserted == stack.getCount()) {
            return ItemStack.EMPTY;
        }
        ItemStack remainder = stack.copy();
        remainder.setCount(stack.getCount() - inserted);
        return remainder;
    }
}
