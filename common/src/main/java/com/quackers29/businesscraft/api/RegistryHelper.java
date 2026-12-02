package com.quackers29.businesscraft.api;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

public interface RegistryHelper {
    <T extends Block> Supplier<T> registerBlock(String name, Supplier<T> block);

    <T extends Item> Supplier<T> registerBlockItem(String name, Supplier<? extends Block> block);

    /**
     * Default stores the instance for unit tests; loaders override with real registration.
     */
    default <T extends Item> Supplier<T> registerItem(String name, Supplier<T> item) {
        T instance = item.get();
        return () -> instance;
    }

    <T extends EntityType<?>> Supplier<T> registerEntityType(String name, Supplier<T> entityType);

    <T extends BlockEntityType<?>> Supplier<T> registerBlockEntityType(String name, Supplier<T> blockEntityType);

    <T extends MenuType<?>> Supplier<T> registerMenuType(String name, Supplier<T> menuType);

    @FunctionalInterface
    interface MenuFactory<T extends net.minecraft.world.inventory.AbstractContainerMenu> {
        T create(int windowId, net.minecraft.world.entity.player.Inventory inv,
                net.minecraft.network.FriendlyByteBuf data);
    }

    <T extends net.minecraft.world.inventory.AbstractContainerMenu> Supplier<MenuType<T>> registerExtendedMenuType(
            String name, MenuFactory<T> factory);

    /**
     * Looks up a registered item by its {@link ResourceLocation}.
     *
     * @param location item registry ID, or {@code null}
     * @return the registered {@link Item}, or {@code null} if {@code location} is {@code null}
     *         or not present in the item registry (never falls back to {@code Items.AIR} for unknown IDs)
     */
    @Nullable
    Item getItem(@Nullable ResourceLocation location);

    /**
     * Shared lookup against {@link BuiltInRegistries#ITEM} matching the {@link #getItem} contract:
     * returns {@code null} for {@code null} or unknown IDs instead of defaulting to {@code Items.AIR}.
     */
    @Nullable
    static Item lookupBuiltInItem(@Nullable ResourceLocation location) {
        if (location == null) {
            return null;
        }
        return BuiltInRegistries.ITEM.getOptional(location).orElse(null);
    }

    ResourceLocation getItemKey(Item item);

    Iterable<Item> getItems();
}
