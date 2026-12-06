package com.quackers29.businesscraft.testutil;

import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.PlatformHelper;
import com.quackers29.businesscraft.api.RegistryHelper;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.entity.TouristTradeCatalog;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Test fixture for the production / upgrade systems. Points the platform config directory at a
 * temp folder, installs a registry helper backed by the vanilla item registry, and snapshots and
 * restores the static CSV registries (and the {@link ConfigLoader} toggles) so tests stay isolated.
 * Call {@link McBootstrap#init()} first.
 */
public final class ProductionTestEnv implements AutoCloseable {
    private static final Class<?>[] REGISTRIES = {
            ProductionRegistry.class, com.quackers29.businesscraft.production.NeedsRegistry.class,
            UpgradeRegistry.class, ResourceRegistry.class, BiomeRegistry.class,
            TouristTradeCatalog.class };

    private final Path configRoot;
    private final PlatformHelper savedPlatform;
    private final RegistryHelper savedRegistry;
    private final boolean savedProductionEnabled;
    private final boolean savedResearchEnabled;
    private final boolean savedLabourAllocation;
    private final int savedLabourReserve;
    private final double savedTaxPenalty;
    private final boolean savedWantStalled;
    private final double savedFallbackShare;
    private final double[] savedReserve;
    private final int savedRelistFailures;
    private final double savedRelistPause;
    private final int savedDaily;
    private final double savedProductionPace;
    private final int savedMinPopForUpkeep;
    private final int savedStarvationLoss;
    private final double savedResearchPace;
    private final Map<Field, Object> savedState = new HashMap<>();

    private ProductionTestEnv(Path configRoot) {
        this.configRoot = configRoot;
        this.savedPlatform = PlatformAccess.platform;
        this.savedRegistry = PlatformAccess.registry;
        this.savedProductionEnabled = ProductionConfig.get().enabled;
        this.savedResearchEnabled = ResearchConfig.get().enabled;
        this.savedLabourAllocation = ProductionConfig.get().labourAllocation;
        this.savedLabourReserve = ProductionConfig.get().labourReservePercent;
        this.savedTaxPenalty = ProductionConfig.get().taxHappinessPenalty;
        this.savedWantStalled = ProductionConfig.get().wantStalledInputs;
        this.savedFallbackShare = com.quackers29.businesscraft.config.EconomyConfig.get().needFallbackShare;
        com.quackers29.businesscraft.config.EconomyConfig eco = com.quackers29.businesscraft.config.EconomyConfig.get();
        this.savedReserve = new double[] {eco.reserveBuyHours, eco.reserveSellHours, eco.reserveFloorLow,
                eco.reserveFloorHigh, eco.reserveMaxCapPercent, eco.wage, eco.maxWage, eco.wageSmoothing,
                com.quackers29.businesscraft.config.ContractConfig.get().relistPriceDrop, eco.refillHours,
                eco.urgencyBuying ? 1 : 0, eco.distressSelling ? 1 : 0,
                com.quackers29.businesscraft.config.ContractConfig.get().distressStoragePercent,
                eco.idleWageShare, eco.upkeepEmergencyHours, eco.buyWhenCheaper ? 1 : 0, eco.makeOrBuyMargin};
        this.savedRelistFailures = com.quackers29.businesscraft.config.ContractConfig.get().relistMaxFailures;
        this.savedRelistPause = com.quackers29.businesscraft.config.ContractConfig.get().relistPauseMinutes;
        this.savedDaily = ProductionConfig.get().dailyTickInterval;
        this.savedProductionPace = ProductionConfig.get().speedMultiplier;
        this.savedMinPopForUpkeep = ProductionConfig.get().minPopForUpkeep;
        this.savedStarvationLoss = ProductionConfig.get().starvationPopulationLoss;
        this.savedResearchPace = ResearchConfig.get().speedMultiplier;
        snapshotRegistries();
        // Every test starts without needs (needs.csv) unless it loads them
        com.quackers29.businesscraft.production.NeedsRegistry.use(List.of());
        PlatformAccess.platform = new TempPlatform(configRoot);
        PlatformAccess.registry = new VanillaItemRegistry();
        ValidationReport.reset();
    }

    /** Installs the fixture. {@code configRoot} is normally a JUnit {@code @TempDir}. */
    public static ProductionTestEnv install(Path configRoot) {
        return new ProductionTestEnv(configRoot);
    }

    public Path businesscraftDir() {
        return configRoot.resolve("businesscraft");
    }

    /** Writes (replacing) a CSV in the temp config folder. */
    public void writeCsv(String fileName, String content) throws IOException {
        Files.createDirectories(businesscraftDir());
        Files.writeString(businesscraftDir().resolve(fileName), content);
    }

    /** Writes {@code needs.csv} (header added) and loads it. */
    public void writeNeeds(String rows) throws IOException {
        writeCsv("needs.csv", "need_id,display_name,min_pop,cycle_minutes,tiers,unmet,unmet_happiness\n" + rows);
        com.quackers29.businesscraft.production.NeedsRegistry.load();
    }

    /** Loads items, productions, upgrades, biomes and tourist trades the way a fresh install does (bundled CSVs). */
    public void loadBundledRegistries() {
        ValidationReport.reset();
        ResourceRegistry.load();
        ProductionRegistry.load();
        com.quackers29.businesscraft.production.NeedsRegistry.load();
        UpgradeRegistry.load();
        BiomeRegistry.load();
        com.quackers29.businesscraft.world.BiomeEffects.load();
        TouristTradeCatalog.load();
    }

    /**
     * Rows written in the old {@code biomes.csv} kit order ({@code biome_ids,variant_id,variant_name,description,
     * weight,starting_nodes,starting_values}) in {@code kits.csv} order. Comment lines ({@code "# "}) and rows of
     * another length are kept as they are.
     */
    public static String kitRows(String oldOrder) {
        StringBuilder out = new StringBuilder();
        for (String line : oldOrder.split("\n", -1)) {
            String[] c = csvFields(line);
            if (line.startsWith("# ") || c.length != 7) {
                out.append(line);
            } else {
                out.append(String.join(",", c[1], c[2], c[3], c[0], c[4], c[5], c[6]));
            }
            out.append('\n');
        }
        return out.substring(0, out.length() - 1);
    }

    /** Splits a CSV line on commas outside double quotes, keeping the quotes. */
    private static String[] csvFields(String line) {
        java.util.List<String> fields = new java.util.ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (char ch : line.toCharArray()) {
            if (ch == '"') {
                quoted = !quoted;
            }
            if (ch == ',' && !quoted) {
                fields.add(field.toString());
                field.setLength(0);
            } else {
                field.append(ch);
            }
        }
        fields.add(field.toString());
        return fields.toArray(String[]::new);
    }

    /** Loads only the item registry from the bundled items.csv. */
    public void loadBundledItems() {
        ResourceRegistry.load();
    }

    /** Registries publish immutable snapshots, so keeping the references is enough. */
    private void snapshotRegistries() {
        try {
            for (Class<?> reg : REGISTRIES) {
                for (Field f : reg.getDeclaredFields()) {
                    int modifiers = f.getModifiers();
                    if (!java.lang.reflect.Modifier.isStatic(modifiers) || java.lang.reflect.Modifier.isFinal(modifiers))
                        continue;
                    Class<?> t = f.getType();
                    if (!Map.class.isAssignableFrom(t) && !List.class.isAssignableFrom(t))
                        continue;
                    f.setAccessible(true);
                    savedState.put(f, f.get(null));
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        try {
            for (Map.Entry<Field, Object> e : savedState.entrySet()) {
                e.getKey().set(null, e.getValue());
            }
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
        PlatformAccess.platform = savedPlatform;
        PlatformAccess.registry = savedRegistry;
        ProductionConfig.get().enabled = savedProductionEnabled;
        ResearchConfig.get().enabled = savedResearchEnabled;
        ProductionConfig.get().labourAllocation = savedLabourAllocation;
        ProductionConfig.get().labourReservePercent = savedLabourReserve;
        ProductionConfig.get().taxHappinessPenalty = savedTaxPenalty;
        ProductionConfig.get().wantStalledInputs = savedWantStalled;
        com.quackers29.businesscraft.config.EconomyConfig.get().needFallbackShare = savedFallbackShare;
        com.quackers29.businesscraft.config.EconomyConfig eco = com.quackers29.businesscraft.config.EconomyConfig.get();
        eco.reserveBuyHours = savedReserve[0];
        eco.reserveSellHours = savedReserve[1];
        eco.reserveFloorLow = (int) savedReserve[2];
        eco.reserveFloorHigh = (int) savedReserve[3];
        eco.reserveMaxCapPercent = (int) savedReserve[4];
        eco.wage = savedReserve[5];
        eco.maxWage = savedReserve[6];
        eco.wageSmoothing = savedReserve[7];
        com.quackers29.businesscraft.config.ContractConfig.get().relistPriceDrop = savedReserve[8];
        eco.refillHours = savedReserve[9];
        eco.urgencyBuying = savedReserve[10] != 0;
        eco.distressSelling = savedReserve[11] != 0;
        com.quackers29.businesscraft.config.ContractConfig.get().distressStoragePercent = (int) savedReserve[12];
        eco.idleWageShare = savedReserve[13];
        eco.upkeepEmergencyHours = savedReserve[14];
        eco.buyWhenCheaper = savedReserve[15] != 0;
        eco.makeOrBuyMargin = savedReserve[16];
        com.quackers29.businesscraft.config.ContractConfig.get().relistMaxFailures = savedRelistFailures;
        com.quackers29.businesscraft.config.ContractConfig.get().relistPauseMinutes = savedRelistPause;
        ProductionConfig.get().dailyTickInterval = savedDaily;
        ProductionConfig.get().speedMultiplier = savedProductionPace;
        ProductionConfig.get().minPopForUpkeep = savedMinPopForUpkeep;
        ProductionConfig.get().starvationPopulationLoss = savedStarvationLoss;
        ResearchConfig.get().speedMultiplier = savedResearchPace;
        ValidationReport.reset();
    }

    private record TempPlatform(Path configDir) implements PlatformHelper {
        @Override public Path getConfigDirectory() { return configDir; }
        @Override public String getModId() { return "businesscraft"; }
        @Override public boolean isClientSide() { return false; }
        @Override public boolean isServerSide() { return true; }
        @Override public String getPlatformName() { return "test"; }
    }

    static final class VanillaItemRegistry implements RegistryHelper {
        @Override public <T extends net.minecraft.world.level.block.Block> Supplier<T> registerBlock(String n, Supplier<T> b) { return () -> null; }
        @Override public <T extends Item> Supplier<T> registerBlockItem(String n, Supplier<? extends net.minecraft.world.level.block.Block> b) { return () -> null; }
        @Override public <T extends net.minecraft.world.entity.EntityType<?>> Supplier<T> registerEntityType(String n, Supplier<T> e) { return () -> null; }
        @Override public <T extends net.minecraft.world.level.block.entity.BlockEntityType<?>> Supplier<T> registerBlockEntityType(String n, Supplier<T> e) { return () -> null; }
        @Override public <T extends net.minecraft.world.inventory.MenuType<?>> Supplier<T> registerMenuType(String n, Supplier<T> m) { return () -> null; }
        @Override public <T extends net.minecraft.world.inventory.AbstractContainerMenu> Supplier<net.minecraft.world.inventory.MenuType<T>> registerExtendedMenuType(String n, MenuFactory<T> f) { return () -> null; }
        @Override public Item getItem(ResourceLocation location) { return location == null ? null : BuiltInRegistries.ITEM.get(location); }
        @Override public ResourceLocation getItemKey(Item item) { return item == null ? null : BuiltInRegistries.ITEM.getKey(item); }
        @Override public Iterable<Item> getItems() { return List.of(); }
    }
}
