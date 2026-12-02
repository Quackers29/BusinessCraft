package com.quackers29.businesscraft.block;

import net.minecraft.world.item.ItemStack;

/** Hand-stack handling for placements rejected from {@code setPlacedBy}. */
public final class PlacementRefund {
    private PlacementRefund() {
    }

    /**
     * Gives back the block consumed by a rejected placement. The hand stack is shrunk by
     * vanilla only after {@code setPlacedBy} returns, so growing it by one nets out to no
     * loss; adding a copy to the inventory instead would duplicate it (N becomes 2N-1).
     */
    public static void refund(boolean creative, ItemStack handStack) {
        if (!creative && !handStack.isEmpty()) {
            handStack.grow(1);
        }
    }
}
