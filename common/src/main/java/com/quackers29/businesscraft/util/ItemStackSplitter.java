package com.quackers29.businesscraft.util;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits oversized item counts into valid stacks.
 * Vanilla {@code ItemStack.save} writes {@code Count} as a signed byte, so a stack above
 * {@link Byte#MAX_VALUE} is corrupted on save/load (128-255 go negative and vanish, 256+ wrap).
 */
public final class ItemStackSplitter {
    private ItemStackSplitter() {
    }

    /** Largest count that survives a save/load round trip for this stack. */
    public static int maxPersistableCount(ItemStack template) {
        return Math.max(1, Math.min(template.getMaxStackSize(), Byte.MAX_VALUE));
    }

    /** Splits {@code count} copies of {@code template} (tags kept) into stacks that persist safely. */
    public static List<ItemStack> split(ItemStack template, long count) {
        List<ItemStack> result = new ArrayList<>();
        if (template.isEmpty() || count <= 0) {
            return result;
        }
        int max = maxPersistableCount(template);
        long remaining = count;
        while (remaining > 0) {
            int piece = (int) Math.min(max, remaining);
            ItemStack stack = template.copy();
            stack.setCount(piece);
            result.add(stack);
            remaining -= piece;
        }
        return result;
    }

    /** Splits every oversized stack in {@code stacks}; stacks already within bounds are kept as is. */
    public static List<ItemStack> normalize(List<ItemStack> stacks) {
        List<ItemStack> result = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.getCount() <= maxPersistableCount(stack)) {
                result.add(stack);
            } else {
                result.addAll(split(stack, stack.getCount()));
            }
        }
        return result;
    }
}
