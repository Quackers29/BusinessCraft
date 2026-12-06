package com.quackers29.businesscraft.world;

import com.quackers29.businesscraft.util.BCIds;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.CsvConfig;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.data.parsers.DataParser;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.function.BiPredicate;

/**
 * The starting kits of {@code kits.csv}: which kit a new town rolls for its biome. What a biome does to a
 * town for its whole life is {@link BiomeEffects} ({@code biomes.csv}).
 */
public class BiomeRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(BiomeRegistry.class);
    // Immutable snapshots; a reload publishes new collections, so readers never see a partial one.
    // Map of BiomeID -> List of Variants
    private static volatile Map<String, List<BiomeKit>> GEN_KITS = Map.of();
    // Variants naming at least one #tag; matched against the biome when looked up
    private static volatile List<BiomeKit> TAG_KITS = List.of();
    private static volatile BiPredicate<String, ResourceLocation> tagLookup = (biome, tag) -> false;
    // Global variants applied to all biomes
    private static volatile List<BiomeKit> GLOBAL_KITS = List.of();

    public static final String CONFIG_FILE_NAME = "kits.csv";
    private static final String HEADER =
            "kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values";

    public static class BiomeKit {
        public List<String> biomeIds; // Biome ids, #biome tags or * this variant applies to
        public String variantId;
        public String variantName;
        public int weight;
        public List<String> startingNodes;
        public Map<String, Float> startingValues;
        public String description;

        public BiomeKit(List<String> biomeIds, String variantId, String variantName, int weight,
                List<String> startingNodes, Map<String, Float> startingValues, String description) {
            this.biomeIds = biomeIds;
            this.variantId = variantId;
            this.variantName = variantName;
            this.weight = weight;
            this.startingNodes = startingNodes;
            this.startingValues = startingValues;
            this.description = description;
        }
    }

    public static void load() {
        Map<String, List<BiomeKit>> byBiome = new HashMap<>();
        List<BiomeKit> tagged = new ArrayList<>();
        List<BiomeKit> global = new ArrayList<>();
        ValidationReport report = ValidationReport.current();

        for (CsvConfig.Row row : CsvConfig.readTable(PlatformAccess.platform.getConfigDirectory(), CONFIG_FILE_NAME,
                HEADER, 7)) {
            String[] parts = row.columns();
            String variantId = parts[0];
            String variantName = parts[1];
            String desc = parts[2];
            int weight = parseWeight(parts[4], row.lineNumber());

            List<String> biomeIds = new ArrayList<>();
            for (String b : DataParser.tokens(parts[3])) {
                String id = b.startsWith("#") ? b.substring(1) : b;
                if (b.equals("*") || BCIds.tryParse(id) != null && !id.isEmpty()) {
                    biomeIds.add(b);
                } else {
                    report.error(CONFIG_FILE_NAME, row.lineNumber(),
                            "'" + b + "' of " + variantId + " is not a biome id, #tag or *");
                }
            }
            if (biomeIds.isEmpty()) {
                report.error(CONFIG_FILE_NAME, row.lineNumber(), variantId + " has no valid biome; row skipped");
                continue;
            }

            List<String> startingNodes = new ArrayList<>();
            for (String entry : DataParser.tokens(parts[5])) {
                if (isStartingNode(entry)) {
                    startingNodes.add(entry);
                } else {
                    report.error(CONFIG_FILE_NAME, row.lineNumber(),
                            "starting node '" + entry + "' of " + variantId + " is not node or node:level");
                }
            }

            Map<String, Float> startingValues = new HashMap<>();
            for (String token : DataParser.tokens(parts[6])) {
                try {
                    ResourceAmount ra = DataParser.parseFixedResource(token);
                    startingValues.put(ra.resourceId, ra.amount);
                } catch (IllegalArgumentException e) {
                    report.error(CONFIG_FILE_NAME, row.lineNumber(),
                            "starting value of " + variantId + ": " + e.getMessage());
                }
            }

            BiomeKit kit = new BiomeKit(biomeIds, variantId, variantName, weight, startingNodes, startingValues,
                    desc);

            if (biomeIds.contains("*")) {
                global.add(kit);
                LOGGER.info("Registered GLOBAL variant: {} ({})", variantId, variantName);
            } else {
                for (String bid : biomeIds) {
                    if (!bid.startsWith("#")) {
                        byBiome.computeIfAbsent(bid, k -> new ArrayList<>()).add(kit);
                    }
                }
                if (biomeIds.stream().anyMatch(bid -> bid.startsWith("#"))) {
                    tagged.add(kit);
                }
                LOGGER.info("Registered variant {} for biomes: {}", variantId, biomeIds);
            }
        }
        byBiome.replaceAll((biome, kits) -> List.copyOf(kits));
        GEN_KITS = Collections.unmodifiableMap(byBiome);
        TAG_KITS = List.copyOf(tagged);
        GLOBAL_KITS = List.copyOf(global);
    }

    private static boolean isStartingNode(String entry) {
        String[] parts = entry.split(":", -1);
        if (parts[0].isBlank() || parts.length > 2) {
            return false;
        }
        try {
            return parts.length == 1 || Integer.parseInt(parts[1]) >= 1;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Supplies the biome tags of the running server, which only exist once its datapacks have
     * loaded. Null forgets them.
     */
    public static void bindRegistries(RegistryAccess registries) {
        if (registries == null) {
            setTagLookup(null);
            return;
        }
        setTagLookup((biomeId, tag) -> {
            ResourceLocation id = BCIds.tryParse(biomeId);
            return id != null && registries.registry(Registries.BIOME)
                    .flatMap(biomes -> biomes.getHolder(ResourceKey.create(Registries.BIOME, id)))
                    .map(holder -> holder.is(TagKey.create(Registries.BIOME, tag)))
                    .orElse(false);
        });
    }

    /**
     * Biome tags from a fixed table instead of a server's datapacks, for runs with no world (the headless
     * production simulation). Keys are biome ids, values their tags without {@code #}. Null forgets them.
     */
    public static void useTagTable(java.util.Map<String, Set<String>> tagsByBiome) {
        if (tagsByBiome == null) {
            setTagLookup(null);
            return;
        }
        java.util.Map<String, Set<String>> table = java.util.Map.copyOf(tagsByBiome);
        setTagLookup((biomeId, tag) -> tag != null
                && table.getOrDefault(biomeId, Set.of()).contains(tag.toString()));
    }

    /** Whether a biome id is in a biome tag ({@code tag} with or without {@code #}), by the bound lookup. */
    public static boolean isInTag(String biomeId, String tag) {
        if (biomeId == null || tag == null) {
            return false;
        }
        ResourceLocation id = BCIds.tryParse(tag.startsWith("#") ? tag.substring(1) : tag);
        return id != null && tagLookup.test(biomeId, id);
    }

    /** Whether a biome id is in a biome tag. Null means no tag matches anything. */
    static void setTagLookup(BiPredicate<String, ResourceLocation> lookup) {
        tagLookup = lookup == null ? (biome, tag) -> false : lookup;
    }

    /** Kits naming the biome by id, then kits naming one of its tags; each kit once. */
    private static List<BiomeKit> specificKits(String biomeId) {
        Set<BiomeKit> kits = new LinkedHashSet<>(GEN_KITS.getOrDefault(biomeId, List.of()));
        if (biomeId != null) {
            for (BiomeKit kit : TAG_KITS) {
                for (String entry : kit.biomeIds) {
                    if (entry.startsWith("#")
                            && tagLookup.test(biomeId, BCIds.tryParse(entry.substring(1)))) {
                        kits.add(kit);
                        break;
                    }
                }
            }
        }
        return new ArrayList<>(kits);
    }

    /**
     * The first plain biome id the kit is listed for, or {@code null} for a global ({@code *}) or
     * tag-only kit.
     */
    public static String homeBiome(BiomeKit kit) {
        if (kit == null || kit.biomeIds == null) {
            return null;
        }
        for (String id : kit.biomeIds) {
            if (id != null && !id.isBlank() && !id.equals("*") && !id.startsWith("#")) {
                return id;
            }
        }
        return null;
    }

    /** The loaded kit with this variant name, or {@code null}. Never rolls. */
    public static BiomeKit findByName(String variantName) {
        for (BiomeKit kit : getAllKits()) {
            if (kit.variantName != null && kit.variantName.equals(variantName)) {
                return kit;
            }
        }
        return null;
    }

    /** Every loaded kit once: biome-specific kits first, then tag kits, then the global ones. */
    public static List<BiomeKit> getAllKits() {
        Set<BiomeKit> seen = new LinkedHashSet<>();
        for (List<BiomeKit> kits : GEN_KITS.values()) {
            seen.addAll(kits);
        }
        seen.addAll(TAG_KITS);
        seen.addAll(GLOBAL_KITS);
        return new ArrayList<>(seen);
    }

    private static int parseWeight(String s, int line) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            ValidationReport.current().warning(CONFIG_FILE_NAME, line, "invalid weight '" + s + "'; using 10");
            return 10;
        }
    }

    /**
     * returns a weighted random BiomeKit for the given biome, or null when no kit with a weight
     * above 0 applies to it
     */
    public static BiomeKit get(String biomeId) {
        List<BiomeKit> candidates = specificKits(biomeId);
        candidates.addAll(GLOBAL_KITS);
        candidates.removeIf(kit -> kit.weight <= 0);

        if (candidates.isEmpty()) {
            return null;
        }

        // Weighted Selection
        int totalWeight = 0;
        for (BiomeKit kit : candidates) {
            totalWeight += kit.weight;
        }

        int roll = new Random().nextInt(totalWeight);
        int current = 0;

        for (BiomeKit kit : candidates) {
            current += kit.weight;
            if (roll < current) {
                LOGGER.info("BiomeRegistry selected variant '{}' for biome '{}' (Roll: {}/{})", kit.variantName,
                        biomeId, roll, totalWeight);
                return kit;
            }
        }

        return candidates.get(0); // Fallback
    }

    /**
     * The kit whose variant name matches, or null. Does not roll a random kit.
     * Used when a rule needs the town's own starting pop and border.
     */
    public static BiomeKit findExactKit(String biomeId, String variantName) {
        if (variantName == null) {
            return null;
        }
        for (BiomeKit kit : specificKits(biomeId)) {
            if (variantName.equals(kit.variantName)) {
                return kit;
            }
        }
        for (BiomeKit kit : GLOBAL_KITS) {
            if (variantName.equals(kit.variantName)) {
                return kit;
            }
        }
        return null;
    }

    /**
     * Retrieves a specific BiomeKit matching the biome and variant name.
     * Used for retrieving starting stats for AI calculations.
     */
    public static BiomeKit getSpecificKit(String biomeId, String variantName) {
        // 1. Check specific variants
        for (BiomeKit kit : specificKits(biomeId)) {
            if (kit.variantName.equals(variantName)) {
                return kit;
            }
        }

        // 2. Check global kits
        for (BiomeKit kit : GLOBAL_KITS) {
            if (kit.variantName.equals(variantName)) {
                return kit;
            }
        }

        // 3. Fallback: If variant name not found (e.g. migration issue or rename), use
        // default random get
        return get(biomeId);
    }
}
