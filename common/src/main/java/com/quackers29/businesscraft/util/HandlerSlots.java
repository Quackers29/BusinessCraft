package com.quackers29.businesscraft.util;

import com.quackers29.businesscraft.api.ItemHandlerHelper;
import net.minecraft.world.item.ItemStack;

/**
 * Slot access to a loader item handler through {@link ItemHandlerHelper}. Forge handlers are not
 * vanilla containers, so common code must never test them with {@code instanceof Container}.
 */
public final class HandlerSlots {
    private HandlerSlots() {
    }

    public static ItemStack get(ItemHandlerHelper helper, Object handler, int slot) {
        if (handler == null || slot < 0 || slot >= helper.getSlots(handler)) {
            return ItemStack.EMPTY;
        }
        return helper.getStackInSlot(handler, slot) instanceof ItemStack stack ? stack : ItemStack.EMPTY;
    }

    public static void set(ItemHandlerHelper helper, Object handler, int slot, ItemStack stack) {
        if (handler != null && slot >= 0 && slot < helper.getSlots(handler)) {
            helper.setStackInSlot(handler, slot, stack);
        }
    }

    public static boolean isEmpty(ItemHandlerHelper helper, Object handler) {
        if (handler == null) {
            return true;
        }
        for (int i = 0; i < helper.getSlots(handler); i++) {
            if (!get(helper, handler, i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public static void clear(ItemHandlerHelper helper, Object handler) {
        if (handler == null) {
            return;
        }
        for (int i = 0; i < helper.getSlots(handler); i++) {
            set(helper, handler, i, ItemStack.EMPTY);
        }
    }
}
