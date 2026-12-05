package com.quackers29.businesscraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A plain item with {@link ItemHints} hover lines. */
public class HintedItem extends Item {
    private final String hintId;
    private final int hintLines;

    public HintedItem(Properties properties, String hintId, int hintLines) {
        super(properties);
        this.hintId = hintId;
        this.hintLines = hintLines;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        ItemHints.append(tooltip, hintId, hintLines);
    }
}
