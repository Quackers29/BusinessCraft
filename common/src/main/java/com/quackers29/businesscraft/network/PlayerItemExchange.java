package com.quackers29.businesscraft.network;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Moves item counts between a player's inventory and town storage.
 * Stacks are matched by item type, which is all the count-based town stores keep, so only
 * plain stacks (no tag, undamaged) take part: damaged, enchanted, named or contract items would
 * otherwise be consumed and come back as fresh plain items.
 */
public final class PlayerItemExchange {
    private PlayerItemExchange() {
    }

    /** True for a stack of {@code item} that can safely be converted to a bare count. */
    public static boolean isPlainStackOf(ItemStack stack, Item item) {
        if (stack == null || !stack.is(item) || stack.isDamaged()) {
            return false;
        }
        // Damageable items carry a bare {Damage:0}; any other tag (enchantments, name, contract data) is not plain.
        return stack.getTag() == null
                || stack.getTag().getAllKeys().stream().allMatch(ItemStack.TAG_DAMAGE::equals);
    }

    /**
     * Removes {@code count} of {@code item} from the player's inventory and carried
     * cursor stack. Does nothing if they do not have enough.
     */
    public static boolean tryTake(ServerPlayer player, Item item, int count) {
        if (player == null) {
            return false;
        }
        List<ItemStack> stacks = new ArrayList<>();
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            stacks.add(inventory.getItem(slot));
        }
        if (player.containerMenu != null) {
            ItemStack carried = player.containerMenu.getCarried();
            if (!carried.isEmpty()) {
                stacks.add(carried);
            }
        }
        return tryTakeFrom(stacks, item, count);
    }

    /**
     * All-or-nothing extract. {@code stacks} entries are mutated only when the
     * full count is available.
     */
    public static boolean tryTakeFrom(List<ItemStack> stacks, Item item, int count) {
        if (item == null || count <= 0 || stacks == null) {
            return false;
        }
        int available = 0;
        for (ItemStack stack : stacks) {
            if (isPlainStackOf(stack, item)) {
                available += stack.getCount();
            }
        }
        if (available < count) {
            return false;
        }
        int remaining = count;
        for (ItemStack stack : stacks) {
            if (remaining <= 0) {
                break;
            }
            if (isPlainStackOf(stack, item)) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
        return remaining == 0;
    }

    /**
     * Gives {@code count} of {@code item} to the player, splitting into max stacks.
     * Overflow that does not fit is dropped at their feet.
     */
    public static void give(ServerPlayer player, Item item, int count) {
        if (player == null || item == null || count <= 0) {
            return;
        }
        int remaining = count;
        int max = Math.max(1, item.getMaxStackSize());
        while (remaining > 0) {
            int piece = Math.min(max, remaining);
            ItemStack stack = new ItemStack(item, piece);
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
            remaining -= piece;
        }
    }
}
