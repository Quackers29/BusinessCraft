package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.util.BCIds;
import com.quackers29.businesscraft.api.PlatformAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ResourceType {
    private static final Logger LOGGER = LoggerFactory.getLogger(ResourceType.class);

    private final String id;
    private final ResourceLocation canonicalItemId;
    private final float baseValue;
    /** Item ids and {@code #item} tags from the {@code equivalents} column, each worth one unit. */
    private final List<String> listedEquivalents;
    private final Map<ResourceLocation, Float> equivalents = new HashMap<>();

    public ResourceType(String id, ResourceLocation canonicalItemId) {
        this(id, canonicalItemId, 1.0f);
    }

    public ResourceType(String id, ResourceLocation canonicalItemId, float baseValue) {
        this(id, canonicalItemId, baseValue, List.of());
    }

    public ResourceType(String id, ResourceLocation canonicalItemId, float baseValue,
            List<String> listedEquivalents) {
        this.listedEquivalents = List.copyOf(listedEquivalents);
        this.id = id;
        this.canonicalItemId = canonicalItemId;
        this.baseValue = baseValue;
    }

    public String getId() {
        return id;
    }

    public ResourceLocation getCanonicalItemId() {
        return canonicalItemId;
    }

    public ResourceLocation getMcItemId() {
        return canonicalItemId;
    }

    public float getBaseValue() {
        return baseValue;
    }

    public Map<ResourceLocation, Float> getEquivalents() {
        return equivalents;
    }

    public List<String> getListedEquivalents() {
        return listedEquivalents;
    }

    ResourceType unexpandedCopy() {
        return new ResourceType(id, canonicalItemId, baseValue, listedEquivalents);
    }

    public void expand() {
        equivalents.put(canonicalItemId, 1.0f);

        Item canonicalItem = (Item) PlatformAccess.getRegistry().getItem(canonicalItemId);
        if (canonicalItem == null || canonicalItem == Items.AIR) {
            LOGGER.warn("Canonical item {} for resource {} not found in registry", canonicalItemId, id);
            return;
        }

        Iterable<Item> allItems = PlatformAccess.getRegistry().getItems();

        for (Item item : allItems) {
            ResourceLocation itemId = PlatformAccess.getRegistry().getItemKey(item);
            if (itemId.equals(canonicalItemId))
                continue;

            // Food saturation logic
            if ("food".equals(id) && item.isEdible()) {
                FoodProperties foodProps = item.getFoodProperties();
                FoodProperties canonicalProps = canonicalItem.getFoodProperties();

                if (foodProps != null && canonicalProps != null) {
                    float saturationRatio = foodProps.getSaturationModifier() / canonicalProps.getSaturationModifier();
                    if (saturationRatio > 0.1f && saturationRatio < 10.0f) {
                        equivalents.put(itemId, saturationRatio);
                    }
                }
            }

            // Heuristics for other resources
            // This is "fuzzy" matching based on name
            String path = itemId.getPath();
            if (id.equals("iron")) {
                if (path.contains("iron_ingot")) {
                    equivalents.put(itemId, 1.0f);
                } else if (path.contains("iron_nugget")) {
                    equivalents.put(itemId, 1.0f / 9.0f);
                } else if (path.contains("iron_block")) {
                    equivalents.put(itemId, 9.0f);
                }
            } else if (id.equals("coal")) {
                if (path.contains("coal") && !path.contains("block") && !path.contains("ore")) {
                    equivalents.put(itemId, 1.0f);
                }
            }
        }

        addListedEquivalents();

        LOGGER.info("Expanded resource {}: found {} equivalents", id, equivalents.size());
    }

    /** A tag adds nothing until the datapacks have loaded; the registry re-expands then. */
    @SuppressWarnings("deprecation") // builtInRegistryHolder is the vanilla way to test an item tag
    private void addListedEquivalents() {
        for (String entry : listedEquivalents) {
            if (!entry.startsWith("#")) {
                equivalents.putIfAbsent(BCIds.parse(entry), 1.0f);
                continue;
            }
            TagKey<Item> tag = TagKey.create(Registries.ITEM, BCIds.parse(entry.substring(1)));
            for (Item item : PlatformAccess.getRegistry().getItems()) {
                if (item.builtInRegistryHolder().is(tag)) {
                    equivalents.putIfAbsent(PlatformAccess.getRegistry().getItemKey(item), 1.0f);
                }
            }
        }
    }

    public float getUnitValue(Item item) {
        ResourceLocation key = PlatformAccess.getRegistry().getItemKey(item);
        return equivalents.getOrDefault(key, 0.0f);
    }
}
