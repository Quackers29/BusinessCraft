package com.quackers29.businesscraft.production;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.CsvConfig;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.data.parsers.DataParser;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

public class UpgradeRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(UpgradeRegistry.class);
    /** Immutable snapshot; a reload publishes a new map, so readers never see a partial one. */
    private static volatile Map<String, UpgradeNode> NODES = Map.of();
    private static final String UPGRADES_FILE = "upgrades.csv";
    private static final String HEADER = "node_id,category,display_name,repeat,prereq_nodes,benefit_description,"
            + "research_minutes,required_items,effects";

    public static void load() {
        // Insertion order is the CSV row order, which upgrades are listed in
        Map<String, UpgradeNode> loaded = new LinkedHashMap<>();
        ValidationReport report = ValidationReport.current();

        for (CsvConfig.Row row : CsvConfig.readTable(PlatformAccess.platform.getConfigDirectory(), UPGRADES_FILE,
                HEADER, 9)) {
            String[] parts = row.columns();
            String id = parts[0];
            String category = parts[1];
            String name = parts[2];
            String desc = parts[5];
            String minutesRaw = parts[6];

            if (id.isEmpty()) {
                report.error(UPGRADES_FILE, row.lineNumber(), "empty node_id; row skipped");
                continue;
            }
            if (loaded.containsKey(id)) {
                report.warning(UPGRADES_FILE, row.lineNumber(),
                        "duplicate node_id '" + id + "'; later row replaces the earlier one");
            }

            float minutes = 0;
            if (!minutesRaw.isEmpty()) {
                try {
                    minutes = DataParser.number(minutesRaw, "research_minutes");
                } catch (IllegalArgumentException e) {
                    report.warning(UPGRADES_FILE, row.lineNumber(),
                            "invalid research minutes '" + minutesRaw + "' for " + id + "; using 0");
                }
            }

            try {
                RepeatSpec repeat = RepeatSpec.parse(parts[3]);
                List<String> prereqs = DataParser.tokens(parts[4]);
                List<ResourceAmount> costs = DataParser.parseFixedResources(parts[7]);
                List<Effect> effects = DataParser.parseEffects(parts[8]);

                UpgradeNode node = new UpgradeNode(id, category, name, repeat, prereqs, desc, effects);
                node.setRequirements(minutes, costs);
                loaded.put(id, node);
                LOGGER.info("Registered upgrade node: {}", id);
            } catch (IllegalArgumentException e) {
                report.error(UPGRADES_FILE, row.lineNumber(), id + ": " + e.getMessage() + "; row skipped");
            }
        }
        NODES = Collections.unmodifiableMap(loaded);
    }

    public static UpgradeNode get(String id) {
        return NODES.get(id);
    }

    public static Collection<UpgradeNode> getAll() {
        return NODES.values();
    }
}
