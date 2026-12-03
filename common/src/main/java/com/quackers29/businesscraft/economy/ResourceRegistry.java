package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.util.BCIds;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.CsvConfig;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.data.parsers.DataParser;
import net.minecraft.resources.ResourceLocation;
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
            ResourceLocation itemId = BCIds.tryParse(mcItemIdStr);
            if (itemId == null) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), "invalid mc_item_id '" + mcItemIdStr
                        + "'; it must be one item (tags go in equivalents); row skipped");
                continue;
            }

            List<String> equivalents = new ArrayList<>();
            for (String entry : DataParser.tokens(parts[3])) {
                String name = entry.startsWith("#") ? entry.substring(1) : entry;
                if (!name.isEmpty() && BCIds.tryParse(name) != null) {
                    equivalents.add(entry);
                } else {
                    report.error(CONFIG_FILE_NAME, row.lineNumber(),
                            "equivalent '" + entry + "' of " + id + " is not an item id or #tag");
                }
            }

            float basePrice = 1.0f;
            if (!parts[4].isEmpty()) {
                try {
                    basePrice = DataParser.number(parts[4], "base_price");
                } catch (IllegalArgumentException e) {
                    report.warning(CONFIG_FILE_NAME, row.lineNumber(),
                            "invalid base price '" + parts[4] + "' for " + id + "; using 1.0");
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
        for (ResourceType type : loaded.values()) {
            type.expand();
        }
        RESOURCES = Collections.unmodifiableMap(loaded);
    }

    public static ResourceType get(String id) {
        return RESOURCES.get(id);
    }
    public static Collection<ResourceType> getAll() {
        return RESOURCES.values();
    }
    public static ResourceType getFor(net.minecraft.world.item.Item item) {
        ResourceLocation itemId = PlatformAccess.getRegistry().getItemKey(item);
        ResourceType match = null;
        for (ResourceType type : RESOURCES.values()) {
            if (type.getEquivalents().containsKey(itemId)) {
                // A resource's own canonical item always belongs to it
                if (itemId.equals(type.getCanonicalItemId())) {
                    return type;
                }
                if (match == null) {
                    match = type;
                }
            }
        }
        return match;
    }

    public static java.util.List<ResourceType> getAllFor(net.minecraft.world.item.Item item) {
        java.util.List<ResourceType> matching = new java.util.ArrayList<>();
        ResourceLocation itemId = PlatformAccess.getRegistry().getItemKey(item);
        for (ResourceType type : RESOURCES.values()) {
            if (type.getEquivalents().containsKey(itemId)) {
                matching.add(type);
            }
        }
        return matching;
    }
}
