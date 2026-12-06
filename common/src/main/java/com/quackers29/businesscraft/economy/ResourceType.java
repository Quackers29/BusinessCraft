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
     * @param food the item's food facts, or null when it is not food
     * @param tags the item tags it belongs to
     */
    public record ItemFacts(ResourceId id, Food food, Set<ResourceId> tags) {
    }

    /**
     * Food facts of an item: hunger points, saturation modifier, and whether eating it can give a harmful effect
     * (rotten flesh, spider eye, raw chicken, pufferfish, poisonous potato).
     */
    public record Food(int nutrition, float saturationModifier, boolean harmful) {
        /** Hunger plus saturation points it restores: {@code nutrition + 2 x nutrition x saturationModifier}. */
        public float score() {
            return nutrition + 2f * nutrition * saturationModifier;
        }
    }

    /** Prefix of an {@code equivalents} entry matching food by its score: {@code @food:<min>..<max>}. */
    public static final String FOOD_RANGE_PREFIX = "@food:";

    /**
     * A food score range from {@code @food:<min>..<max>}: min inclusive, max exclusive, either end may be left
     * out ({@code @food:15..}, {@code @food:..8}).
     */
    public record FoodRange(float min, float max) {
        public boolean contains(float score) {
            return score >= min && score < max;
        }

        /** Parses the part after {@code @food:}; null when it is not {@code <min>..<max>} with min below max. */
        public static FoodRange parse(String text) {
            int dots = text.indexOf("..");
            if (dots < 0) {
                return null;
            }
            try {
                String low = text.substring(0, dots).trim();
                String high = text.substring(dots + 2).trim();
                float min = low.isEmpty() ? 0f : Float.parseFloat(low);
                float max = high.isEmpty() ? Float.POSITIVE_INFINITY : Float.parseFloat(high);
                return min >= 0 && min < max ? new FoodRange(min, max) : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    private final String id;
    private final ResourceId canonicalItemId;
    /** Emeralds per unit from the {@code base_price} column; 0 when blank. */
    private final float basePrice;
    /** Item ids and {@code #item} tags from the {@code equivalents} column, each worth one unit. */
    private final List<String> listedEquivalents;
    private final Map<ResourceId, Float> equivalents = new HashMap<>();
    /** Items matched only by an {@code @food:} range; an item listed by id or tag elsewhere wins over them. */
    private final Set<ResourceId> rangeMatched = new java.util.HashSet<>();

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

    /** Whether the item counts only through an {@code @food:} range, not by id, tag or as the canonical item. */
    public boolean isRangeMatched(ResourceId itemId) {
        return rangeMatched.contains(itemId);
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
        addFoodRanges(canonical, allItems);

        LOGGER.info("Expanded resource {}: found {} equivalents", id, equivalents.size());
    }

    /**
     * Food whose score falls in an {@code @food:} range, worth its score over the canonical item's. Harmful food
     * never counts. Items already listed by id or tag keep their value.
     */
    private void addFoodRanges(ItemFacts canonical, Collection<ItemFacts> allItems) {
        for (String entry : listedEquivalents) {
            if (!entry.startsWith(FOOD_RANGE_PREFIX)) {
                continue;
            }
            FoodRange range = FoodRange.parse(entry.substring(FOOD_RANGE_PREFIX.length()));
            if (range == null) {
                continue; // the registry reports it when it loads the CSV
            }
            if (canonical.food() == null || !(canonical.food().score() > 0)) {
                LOGGER.warn("Resource {} matches food by {} but its item {} is not food; the range adds nothing",
                        id, entry, canonicalItemId);
                continue;
            }
            float canonicalScore = canonical.food().score();
            for (ItemFacts item : allItems) {
                Food food = item.food();
                if (food == null || food.harmful() || !range.contains(food.score())) {
                    continue;
                }
                if (equivalents.putIfAbsent(item.id(), food.score() / canonicalScore) == null) {
                    rangeMatched.add(item.id());
                }
            }
        }
    }

    /** A tag adds nothing until the datapacks have loaded; the registry re-expands then. */
    private void addListedEquivalents(Collection<ItemFacts> allItems) {
        for (String entry : listedEquivalents) {
            if (entry.startsWith(FOOD_RANGE_PREFIX)) {
                continue;
            }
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
