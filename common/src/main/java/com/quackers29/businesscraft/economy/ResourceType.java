package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.core.ResourceId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ResourceType {
    private static final Logger LOGGER = LoggerFactory.getLogger(ResourceType.class);

    /**
     * What matching needs to know about a registered item.
     *
     * @param foodSaturation the saturation modifier, or null when the item is not food
     * @param tags           the item tags it belongs to
     */
    public record ItemFacts(ResourceId id, Float foodSaturation, Set<ResourceId> tags) {
    }

    private final String id;
    private final ResourceId canonicalItemId;
    /** Emeralds per unit from the {@code base_price} column; 0 when blank. */
    private final float basePrice;
    /** Item ids and {@code #item} tags from the {@code equivalents} column, each worth one unit. */
    private final List<String> listedEquivalents;
    private final Map<ResourceId, Float> equivalents = new HashMap<>();

    public ResourceType(String id, ResourceId canonicalItemId) {
        this(id, canonicalItemId, 0.0f);
    }

    public ResourceType(String id, ResourceId canonicalItemId, float basePrice) {
        this(id, canonicalItemId, basePrice, List.of());
    }

    public ResourceType(String id, ResourceId canonicalItemId, float basePrice,
            List<String> listedEquivalents) {
        this.listedEquivalents = List.copyOf(listedEquivalents);
        this.id = id;
        this.canonicalItemId = canonicalItemId;
        this.basePrice = basePrice;
    }

    public String getId() {
        return id;
    }

    public ResourceId getCanonicalItemId() {
        return canonicalItemId;
    }

    public float getBasePrice() {
        return basePrice;
    }

    public Map<ResourceId, Float> getEquivalents() {
        return equivalents;
    }

    public List<String> getListedEquivalents() {
        return listedEquivalents;
    }

    ResourceType unexpandedCopy() {
        return new ResourceType(id, canonicalItemId, basePrice, listedEquivalents);
    }

    /** Rebuilds the equivalents from the registered items. */
    public void expand(Collection<ItemFacts> allItems) {
        equivalents.put(canonicalItemId, 1.0f);

        ItemFacts canonical = allItems.stream().filter(f -> canonicalItemId.equals(f.id())).findFirst().orElse(null);
        if (canonical == null || ResourceId.AIR.equals(canonicalItemId)) {
            LOGGER.warn("Canonical item {} for resource {} not found in registry", canonicalItemId, id);
            return;
        }

        for (ItemFacts item : allItems) {
            ResourceId itemId = item.id();
            if (itemId.equals(canonicalItemId))
                continue;

            // Food saturation logic
            if ("food".equals(id) && item.foodSaturation() != null && canonical.foodSaturation() != null) {
                float saturationRatio = item.foodSaturation() / canonical.foodSaturation();
                if (saturationRatio > 0.1f && saturationRatio < 10.0f) {
                    equivalents.put(itemId, saturationRatio);
                }
            }

            // Heuristics for other resources
            // This is "fuzzy" matching based on name
            String path = itemId.path();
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

        addListedEquivalents(allItems);

        LOGGER.info("Expanded resource {}: found {} equivalents", id, equivalents.size());
    }

    /** A tag adds nothing until the datapacks have loaded; the registry re-expands then. */
    private void addListedEquivalents(Collection<ItemFacts> allItems) {
        for (String entry : listedEquivalents) {
            if (!entry.startsWith("#")) {
                equivalents.putIfAbsent(ResourceId.parse(entry), 1.0f);
                continue;
            }
            ResourceId tag = ResourceId.parse(entry.substring(1));
            for (ItemFacts item : allItems) {
                if (item.tags().contains(tag)) {
                    equivalents.putIfAbsent(item.id(), 1.0f);
                }
            }
        }
    }
    public float getUnitValue(ResourceId itemId) {
        return equivalents.getOrDefault(itemId, 0.0f);
    }
}
