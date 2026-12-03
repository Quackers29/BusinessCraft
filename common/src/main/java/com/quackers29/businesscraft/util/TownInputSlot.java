package com.quackers29.businesscraft.util;

import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import net.minecraft.world.item.ItemStack;

/** What the Town Interface input slot (slot 0) takes from players and automation. */
public final class TownInputSlot {
    private TownInputSlot() {
    }

    /**
     * Contract cargo, or a plain item listed as a town resource (items.csv and its equivalents).
     * Anything carrying NBT (enchanted, damaged, renamed, filled) would be destroyed on deposit.
     */
    public static boolean accepts(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (ContractItemHelper.isContractItem(stack)) {
            return true;
        }
        return !ItemStackTags.hasData(stack) && ResourceRegistry.getFor(McIds.id(stack.getItem())) != null;
    }
}
