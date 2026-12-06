package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.util.BCIds;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.CsvConfig;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.data.parsers.DataParser;
import com.quackers29.businesscraft.mc.McIds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ResourceRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(ResourceRegistry.class);
    /** Immutable snapshot; a reload publishes a new map, so readers never see a partial one. */
    private static volatile Map<String, ResourceType> RESOURCES = Map.of();
    private static final String CONFIG_FILE_NAME = "items.csv";
    private static final String HEADER = "item_id,display_name,mc_item_id,equivalents,base_price";

    public static void load() {
        Map<String, ResourceType> loaded = new HashMap<>();
        ValidationReport report = ValidationReport.current();

        for (CsvConfig.Row row : CsvConfig.readTable(PlatformAccess.platform.getConfigDirectory(), CONFIG_FILE_NAME,
                HEADER, 3)) {
            String[] parts = row.columns();
            String id = parts[0];
            String mcItemIdStr = parts[2];
            if (id.isEmpty() || mcItemIdStr.isEmpty()) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), "empty item_id or mc_item_id; row skipped");
                continue;
            }
            if (loaded.containsKey(id)) {
                report.warning(CONFIG_FILE_NAME, row.lineNumber(),
                        "duplicate item_id '" + id + "'; later row replaces the earlier one");
            }
            ResourceId itemId = ResourceId.tryParse(mcItemIdStr);
            if (itemId == null) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), "invalid mc_item_id '" + mcItemIdStr
                        + "'; it must be one item (tags go in equivalents); row skipped");
                continue;
            }

            List<String> equivalents = new ArrayList<>();
            for (String entry : DataParser.tokens(parts[3])) {
                if (entry.startsWith(ResourceType.FOOD_RANGE_PREFIX)) {
                    if (ResourceType.FoodRange.parse(entry.substring(ResourceType.FOOD_RANGE_PREFIX.length())) != null) {
                        equivalents.add(entry);
                    } else {
                        report.error(CONFIG_FILE_NAME, row.lineNumber(), "food range '" + entry + "' of " + id
                                + " is not @food:<min>..<max> with min below max");
                    }
                    continue;
                }
                String name = entry.startsWith("#") ? entry.substring(1) : entry;
                if (!name.isEmpty() && ResourceId.tryParse(name) != null) {
                    equivalents.add(entry);
                } else {
                    report.error(CONFIG_FILE_NAME, row.lineNumber(),
                            "equivalent '" + entry + "' of " + id + " is not an item id or #tag");
                }
            }

            float basePrice = 0.0f;
            if (!parts[4].isEmpty()) {
                try {
                    basePrice = DataParser.number(parts[4], "base_price");
                } catch (IllegalArgumentException e) {
                    basePrice = -1.0f;
                }
                if (basePrice <= 0) {
                    report.warning(CONFIG_FILE_NAME, row.lineNumber(), "base price '" + parts[4] + "' for " + id
                            + " is not a number above 0; using the recipe price");
                    basePrice = 0.0f;
                }
            }
            loaded.put(id, new ResourceType(id, itemId, basePrice, equivalents));
        }

        publish(loaded);
    }

    /** Re-expands every resource once item tags have been loaded or changed. */
    public static void refreshTags() {
        Map<String, ResourceType> refreshed = new HashMap<>();
        RESOURCES.forEach((id, type) -> refreshed.put(id, type.unexpandedCopy()));
        publish(refreshed);
    }

    private static void publish(Map<String, ResourceType> loaded) {
        var catalog = McIds.catalog();
        for (ResourceType type : loaded.values()) {
            type.expand(catalog);
        }
        RESOURCES = Collections.unmodifiableMap(new java.util.TreeMap<>(loaded)); // by id: lookups are repeatable
    }

    public static ResourceType get(String id) {
        return RESOURCES.get(id);
    }
    public static Collection<ResourceType> getAll() {
        return RESOURCES.values();
    }
    /**
     * The resource an item counts towards, or null if none covers it. A resource's own canonical item belongs to
     * it; then a resource listing the item by id or tag; then one matching it by an {@code @food:} range. Ties go
     * to the first resource by id.
     */
    public static ResourceType getFor(ResourceId itemId) {
        ResourceType listed = null;
        ResourceType ranged = null;
        for (ResourceType type : RESOURCES.values()) {
            if (type.getEquivalents().containsKey(itemId)) {
                if (itemId.equals(type.getCanonicalItemId())) {
                    return type;
                }
                if (type.isRangeMatched(itemId)) {
                    if (ranged == null) {
                        ranged = type;
                    }
                } else if (listed == null) {
                    listed = type;
                }
            }
        }
        return listed != null ? listed : ranged;
    }

    public static java.util.List<ResourceType> getAllFor(ResourceId itemId) {
        java.util.List<ResourceType> matching = new java.util.ArrayList<>();
        for (ResourceType type : RESOURCES.values()) {
            if (type.getEquivalents().containsKey(itemId)) {
                matching.add(type);
            }
        }
        return matching;
    }
}
