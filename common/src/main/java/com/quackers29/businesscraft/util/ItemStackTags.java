package com.quackers29.businesscraft.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Consumer;

/**
 * The only place common code touches {@link ItemStack} NBT. 1.21.1 replaces stack tags with data
 * components, so the port changes these method bodies instead of every call site.
 *
 * <p>Reads return copies and writes go through {@link #updateData}, because component data
 * cannot be mutated in place.
 */
public final class ItemStackTags {
    private ItemStackTags() {
    }

    /** True if the stack carries any NBT at all (damage, enchantments, name, custom data...). */
    public static boolean hasData(ItemStack stack) {
        return stack.hasTag();
    }

    /** True if the stack carries nothing beyond the damage counter of a damageable item. */
    public static boolean hasNoDataBesidesDamage(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null || tag.getAllKeys().stream().allMatch(ItemStack.TAG_DAMAGE::equals);
    }

    /** The boolean stored under {@code key}, or {@code false} if absent. */
    public static boolean getBoolean(ItemStack stack, String key) {
        return stack.hasTag() && stack.getTag().getBoolean(key);
    }

    /** A copy of the compound stored under {@code key}, empty if absent. */
    public static CompoundTag getCompound(ItemStack stack, String key) {
        return stack.hasTag() ? stack.getTag().getCompound(key).copy() : new CompoundTag();
    }

    /** Applies {@code changes} to the stack's custom data. */
    public static void updateData(ItemStack stack, Consumer<CompoundTag> changes) {
        changes.accept(stack.getOrCreateTag());
    }

    /** Replaces the stack's tooltip lore. */
    public static void setLore(ItemStack stack, List<Component> lines) {
        ListTag lore = new ListTag();
        for (Component line : lines) {
            lore.add(StringTag.valueOf(Component.Serializer.toJson(line)));
        }
        stack.getOrCreateTagElement(ItemStack.TAG_DISPLAY).put(ItemStack.TAG_LORE, lore);
    }

    /** True if both stacks are the same item with identical data; counts are ignored. */
    public static boolean isSameItemSameData(ItemStack first, ItemStack second) {
        return ItemStack.isSameItemSameTags(first, second);
    }

    /** Writes the stack into {@code target} and returns it. */
    public static CompoundTag save(ItemStack stack, CompoundTag target) {
        return stack.save(target);
    }

    /** Reads a stack written by {@link #save}; unreadable data gives {@link ItemStack#EMPTY}. */
    public static ItemStack load(CompoundTag tag) {
        return ItemStack.of(tag);
    }
}
