package com.quackers29.businesscraft.fabric.platform;

import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.api.SlotBasedStorageAccess;
import com.quackers29.businesscraft.util.VanillaContainerHandlers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/**
 * Fabric implementation of ItemHandlerHelper
 * Uses vanilla SimpleContainer instead of Forge's ItemStackHandler
 */
public class FabricItemHandlerHelper implements ItemHandlerHelper {
    private static final Logger LOGGER = LoggerFactory.getLogger(FabricItemHandlerHelper.class);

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
    public Object createLazyOptional(Object itemHandler) {
        // Fabric doesn't use LazyOptional, so we just wrap it in a Java Optional or
        // return it directly
        // For compatibility with common code that expects an object, we'll use Optional
        return Optional.ofNullable(itemHandler);
    }

    @Override
    public boolean isItemHandlerCapability(Object capability) {
        // Fabric doesn't use Forge capabilities
        return false;
    }

    @Override
    public Object getEmptyLazyOptional() {
        return Optional.empty();
    }

    @Override
    public Object castLazyOptional(Object lazyOptional, Object capability) {
        // Since we don't use capabilities, just return the value if present
        if (lazyOptional instanceof Optional<?> optional) {
            return optional.orElse(null);
        }
        return lazyOptional;
    }

    @Override
    public Object createCustomItemStackHandler(int size, Runnable onContentsChanged) {
        return VanillaContainerHandlers.extractionOnly(size, onContentsChanged);
    }

    @Override
    public Object createFilteredItemStackHandler(int size, java.util.function.Predicate<ItemStack> accepts,
            Runnable onContentsChanged) {
        return VanillaContainerHandlers.filtered(size, accepts, onContentsChanged);
    }

    @Override
    public void invalidateLazyOptional(Object lazyOptional) {
        // No-op for Optional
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

    @Override
    public Object createStorageWrapper(SlotBasedStorageAccess storage) {
        return new SimpleContainer(storage.getSlotCount()) {
            @Override
            public int getContainerSize() {
                return storage.getSlotCount();
            }

            @Override
            public ItemStack getItem(int slot) {
                if (slot < 0 || slot >= storage.getSlotCount()) {
                    return ItemStack.EMPTY;
                }
                ItemStack stack = storage.getSlot(slot);
                return stack != null ? stack : ItemStack.EMPTY;
            }

            @Override
            public void setItem(int slot, ItemStack stack) {
                if (slot < 0 || slot >= storage.getSlotCount()) {
                    return;
                }
                storage.setSlot(slot, stack != null ? stack : ItemStack.EMPTY);
                storage.onContentsChanged(slot);
            }

            @Override
            public ItemStack removeItem(int slot, int amount) {
                if (amount <= 0 || slot < 0 || slot >= storage.getSlotCount()) {
                    return ItemStack.EMPTY;
                }
                ItemStack existing = getItem(slot);
                if (existing.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                int toRemove = Math.min(amount, existing.getCount());
                ItemStack extracted = existing.copy();
                extracted.setCount(toRemove);

                ItemStack remaining = existing.copy();
                remaining.shrink(toRemove);
                storage.setSlot(slot, remaining.isEmpty() ? ItemStack.EMPTY : remaining);
                storage.onContentsChanged(slot);
                return extracted;
            }

            @Override
            public ItemStack removeItemNoUpdate(int slot) {
                if (slot < 0 || slot >= storage.getSlotCount()) {
                    return ItemStack.EMPTY;
                }
                ItemStack existing = getItem(slot);
                if (existing.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                storage.setSlot(slot, ItemStack.EMPTY);
                storage.onContentsChanged(slot);
                return existing;
            }

            @Override
            public void clearContent() {
                for (int i = 0; i < storage.getSlotCount(); i++) {
                    storage.setSlot(i, ItemStack.EMPTY);
                    storage.onContentsChanged(i);
                }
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
        };
    }
}
