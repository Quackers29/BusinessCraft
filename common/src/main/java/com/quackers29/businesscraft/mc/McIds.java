package com.quackers29.businesscraft.mc;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.util.BCIds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The boundary between {@link ResourceId} and Minecraft's item registry. Domain packages name items
 * only by id and come here when a real item or stack is needed.
 */
public final class McIds {
    private McIds() {
    }

    public static ResourceId id(ResourceLocation location) {
        return location == null ? null : new ResourceId(location.getNamespace(), location.getPath());
    }

    /** The registry id of an item, or null for null or an unregistered item. */
    public static ResourceId id(Item item) {
        if (item == null) {
            return null;
        }
        return id((ResourceLocation) PlatformAccess.getRegistry().getItemKey(item));
    }

    public static ResourceLocation location(ResourceId id) {
        return id == null ? null : BCIds.of(id.namespace(), id.path());
    }

    /** The registered item, or null when the id is null or unknown. */
    public static Item item(ResourceId id) {
        if (id == null) {
            return null;
        }
        Object item = PlatformAccess.getRegistry().getItem(location(id));
        return item instanceof Item found ? found : null;
    }

    /** Whether the id names a registered item other than air. */
    public static boolean exists(ResourceId id) {
        Item item = item(id);
        return item != null && item != Items.AIR;
    }

    /** A stack of the item, or {@link ItemStack#EMPTY} when the id is unknown. */
    public static ItemStack stack(ResourceId id, int count) {
        Item item = item(id);
        return item == null ? ItemStack.EMPTY : new ItemStack(item, count);
    }

    /** The item's name in the server's language, or the id itself when the item is unknown. */
    public static String displayName(ResourceId id) {
        Item item = item(id);
        return item == null ? String.valueOf(id) : item.getDescription().getString();
    }

    /** The item's translation key, or the id itself when the item is unknown. */
    public static String translationKey(ResourceId id) {
        Item item = item(id);
        return item == null ? String.valueOf(id) : item.getDescriptionId();
    }

    /** Emeralds paid out as rewards; a constant item, so no registry lookup can lose a payment. */
    public static ItemStack emeralds(int count) {
        return new ItemStack(Items.EMERALD, count);
    }

    /** An id-keyed map re-keyed by item for icon drawing; unknown ids are left out. */
    public static <V> Map<Item, V> byItem(Map<ResourceId, V> byId) {
        Map<Item, V> view = new LinkedHashMap<>();
        byId.forEach((id, value) -> {
            Item item = item(id);
            if (item != null) {
                view.put(item, value);
            }
        });
        return view;
    }

    /** Every registered item with the facts resource matching needs. */
    public static List<ResourceType.ItemFacts> catalog() {
        List<ResourceType.ItemFacts> facts = new ArrayList<>();
        Iterable<Item> items = PlatformAccess.getRegistry().getItems();
        for (Item item : items) {
            FoodProperties food = item.isEdible() ? item.getFoodProperties() : null;
            facts.add(new ResourceType.ItemFacts(id(item), food == null ? null : food.getSaturationModifier()));
        }
        return facts;
    }

    /** Every registered item belonging to the given {@code namespace:path} item tag. */
    @SuppressWarnings("deprecation") // builtInRegistryHolder is the vanilla way to test an item tag
    public static List<ResourceId> itemsInTag(String tagName) {
        List<ResourceId> result = new ArrayList<>();
        var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                com.quackers29.businesscraft.util.BCIds.parse(tagName));
        for (Item item : PlatformAccess.getRegistry().getItems()) {
            if (item.builtInRegistryHolder().is(tag)) {
                ResourceId rid = id(item);
                if (rid != null) {
                    result.add(rid);
                }
            }
        }
        return result;
    }
}
