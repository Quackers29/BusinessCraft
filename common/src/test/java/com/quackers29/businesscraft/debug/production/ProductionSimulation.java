package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.PlatformHelper;
import com.quackers29.businesscraft.api.RegistryHelper;
import com.quackers29.businesscraft.client.showcase.ShowcaseProductionLayout;
import com.quackers29.businesscraft.contract.Contract;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.util.BcRandom;
import com.quackers29.businesscraft.util.GameClock;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Ticks the live production, research and contract code with no world: the nine towns of
 * {@link ShowcaseProductionLayout}, each with its chosen biome kit and nothing else, left alone for a number
 * of production-hours. The same layout and {@link ProductionTimeScale} back the live
 * {@code --production} world. Events go through {@link ProductionEvents} into {@link ProductionEventLog},
 * which writes the {@link ProductionReport} when it closes; this run adds the escrow check, which needs
 * the live contract board.
 */
public final class ProductionSimulation {
    public static final String HOURS_PROPERTY = "businesscraft.productionSim.hours";
    public static final String TIME_SCALE_PROPERTY = "businesscraft.productionSim.timeScale";
    public static final String SPACING_PROPERTY = "businesscraft.productionSim.spacing";
    public static final String DIR_PROPERTY = "businesscraft.productionSim.dir";
    public static final String SEED_PROPERTY = "businesscraft.productionSim.seed";
    /** Short enough for {@code ./gradlew test}. {@code productionSim} raises it. */
    public static final double DEFAULT_HOURS = 2.0;
    public static final double DEFAULT_TIME_SCALE = ShowcaseProductionLayout.TIME_SCALE;
    public static final long DEFAULT_SEED = 29L;
    private static final long MILLIS_PER_TICK = 50L;
    /**
     * Snapshots are as far apart in production time as the live world's hourly ones at its time scale:
     * every 1,000 ticks at T = 20, every 20,000 at T = 1.
     */
    static long snapshotTicks(double timeScale) {
        return Math.max(1L, Math.round(ProductionEventLog.TICKS_PER_HOUR * ShowcaseProductionLayout.TIME_SCALE
                / timeScale));
    }

    private static volatile boolean booted;

    private ProductionSimulation() {
    }

    /**
     * @param productionHours real hours of play at default settings to simulate
     * @param timeScale       how many times faster than default the run goes ({@link ProductionTimeScale})
     */
    public record Request(double productionHours, double timeScale, long seed, int spacing, Path outputDir) {
        public static Request fromProperties() {
            return new Request(doubleProperty(HOURS_PROPERTY, DEFAULT_HOURS),
                    doubleProperty(TIME_SCALE_PROPERTY, DEFAULT_TIME_SCALE),
                    longProperty(SEED_PROPERTY, DEFAULT_SEED),
                    (int) longProperty(SPACING_PROPERTY, ShowcaseProductionLayout.SPACING),
                    Path.of(System.getProperty(DIR_PROPERTY, Path.of("build", "production-sim").toString())));
        }

        public Request withOutputDir(Path dir) {
            return new Request(productionHours, timeScale, seed, spacing, dir);
        }

        public long ticks() {
            return Math.max(1L, Math.round(productionHours * ProductionReport.TICKS_PER_PRODUCTION_HOUR / timeScale));
        }
    }

    public record Result(Path eventsCsv, Path summaryCsv, Path summaryMarkdown, ProductionReport.Result report,
            long ticks, long seed) {
    }

    public static Result run(Request request) throws IOException {
        if (request == null || !(request.productionHours() > 0) || !(request.timeScale() > 0)
                || request.outputDir() == null) {
            throw new IllegalArgumentException("production hours, time scale and output directory are required");
        }
        if (request.spacing() < 2 * ShowcaseProductionLayout.BORDER_RADIUS) {
            throw new IllegalArgumentException("towns closer than " + 2 * ShowcaseProductionLayout.BORDER_RADIUS
                    + " blocks cannot be placed");
        }
        boot();
        Files.createDirectories(request.outputDir());
        Path configDir = Files.createTempDirectory("businesscraft-sim-config");
        copyBundledCsvs(configDir.resolve("businesscraft"));

        PlatformHelper previousPlatform = PlatformAccess.platform;
        RegistryHelper previousRegistry = PlatformAccess.registry;
        boolean production = ProductionConfig.get().enabled;
        boolean research = ResearchConfig.get().enabled;
        boolean contracts = ContractConfig.get().enabled;
        boolean eventLog = ProductionConfig.get().eventLog;
        int border = GeneralConfig.get().defaultBorderRadius;
        ProductionTimeScale.Settings timing = ProductionTimeScale.Settings.current();
        Map<String, ?> recipes = copyMap(ProductionRegistry.class, "RECIPES");
        Map<String, ?> nodes = copyMap(UpgradeRegistry.class, "NODES");
        Map<String, ?> resources = copyMap(ResourceRegistry.class, "RESOURCES");
        Map<String, List<?>> kits = copyKitMap();
        List<?> globalKits = copyGlobalKits();
        List<?> tagKits = copyTagKits();

        ProductionEventLog log = null;
        try {
            PlatformAccess.platform = new SimPlatform(configDir);
            PlatformAccess.registry = new SimRegistry();
            ResourceRegistry.load();
            ProductionRegistry.load();
            UpgradeRegistry.load();
            BiomeRegistry.load();

            ProductionConfig.get().enabled = true;
            ResearchConfig.get().enabled = true;
            ContractConfig.get().enabled = true;
            ProductionConfig.get().eventLog = true;
            GeneralConfig.get().defaultBorderRadius = ShowcaseProductionLayout.BORDER_RADIUS;
            ProductionTimeScale.apply(request.timeScale());

            BcRandom.reseed(request.seed());
            GlobalMarket.get().reset();
            long[] millis = {0L};
            GameClock.set(() -> millis[0]);
            TownManager.clearInstances();

            TownManager manager = TownManager.createHeadless();
            List<Town> towns = new ArrayList<>();
            ContractBoard board = ContractBoard.headless(id -> manager.getTown(id));
            manager.attachHeadlessContracts(board);

            log = ProductionEventLog.open(request.outputDir());
            ProductionEventContext.setGameTick(0L);
            Map<String, String> run = new LinkedHashMap<>(ProductionTimeScale.Settings.current().describe());
            run.put("time_scale", Double.toString(request.timeScale()));
            run.put("spacing", Integer.toString(request.spacing()));
            run.put("seed", Long.toString(request.seed()));
            run.put("source", "headless");
            ProductionEvents.runInfo(run);
            for (ShowcaseProductionLayout.TownSpec spec : ShowcaseProductionLayout.TOWNS) {
                BiomeRegistry.BiomeKit kit = BiomeRegistry.findByName(spec.kit());
                if (kit == null) {
                    throw new IllegalStateException("Bundled biomes.csv has no " + spec.kit() + " kit");
                }
                String biome = BiomeRegistry.homeBiome(kit) == null ? "minecraft:plains" : BiomeRegistry.homeBiome(kit);
                UUID id = UUID.nameUUIDFromBytes(("businesscraft:showcase:" + spec.name())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                Town town = new Town(id, new BlockPos(spec.dx(request.spacing()), 64, spec.dz(request.spacing())),
                        spec.name());
                manager.addExistingTown(town);
                town.setBiome(biome);
                town.setBiomeVariant(kit.variantName);
                ProductionEvents.townCreated(town);
                TownManager.applyStartingKit(town, kit);
                towns.add(town);
            }
            snapshot(towns);

            long ticks = request.ticks();
            long snapshotTicks = snapshotTicks(request.timeScale());
            for (long tick = 1; tick <= ticks; tick++) {
                millis[0] = tick * MILLIS_PER_TICK;
                ProductionEventContext.setGameTick(tick);
                GlobalMarket.get().advanceTo(tick);
                for (Town town : towns) {
                    town.tick();
                }
                board.tick(null);
                if (tick % snapshotTicks == 0) {
                    snapshot(towns);
                }
            }
            if (ticks % snapshotTicks != 0) {
                snapshot(towns);
            }
            ProductionReport.Check escrow = escrowMatchesOpenContracts(towns, board);

            ProductionEventLog.close();
            ProductionReport.Result report = ProductionReport.write(log.eventsPath(), log.reportPath(),
                    List.of(escrow), log.droppedShortStalls(), log.mergedWorkUnitChanges());
            Result result = new Result(log.eventsPath(), log.summaryCsvPath(), log.summaryMarkdownPath(), report,
                    ticks, request.seed());
            log = null;
            return result;
        } finally {
            if (log != null) {
                ProductionEventLog.close();
            }
            GameClock.reset();
            BcRandom.reset();
            GlobalMarket.get().reset();
            TownManager.clearInstances();
            ContractBoard.clearInstances();
            ProductionConfig.get().enabled = production;
            ResearchConfig.get().enabled = research;
            ContractConfig.get().enabled = contracts;
            ProductionConfig.get().eventLog = eventLog;
            GeneralConfig.get().defaultBorderRadius = border;
            timing.install();
            restoreMap(ProductionRegistry.class, "RECIPES", recipes);
            restoreMap(UpgradeRegistry.class, "NODES", nodes);
            restoreMap(ResourceRegistry.class, "RESOURCES", resources);
            restoreKitMap(kits);
            restoreGlobalKits(globalKits);
            restoreTagKits(tagKits);
            PlatformAccess.platform = previousPlatform;
            PlatformAccess.registry = previousRegistry;
            deleteTree(configDir);
        }
    }

    private static void snapshot(List<Town> towns) {
        for (Town town : towns) {
            ProductionEvents.snapshot(town);
        }
        ProductionEvents.market();
    }

    /**
     * Every unit a town holds in escrow belongs to an auction that is still open: listed goods of its own
     * open auctions, its bids on open auctions, and the courier fee of auctions it won that are not
     * delivered yet.
     */
    static ProductionReport.Check escrowMatchesOpenContracts(List<Town> towns, ContractBoard board) {
        Map<UUID, Map<String, Long>> expected = new LinkedHashMap<>();
        String currency = com.quackers29.businesscraft.mc.Currency.ledgerId();
        for (Contract contract : board.getContracts()) {
            if (!(contract instanceof SellContract sc) || sc.isCompleted()) {
                continue;
            }
            if (sc.getWinningTownId() == null) {
                if (sc.getIssuerTownId() != null) {
                    expected.computeIfAbsent(sc.getIssuerTownId(), k -> new TreeMap<>())
                            .merge(sc.getResourceId(), sc.getQuantity(), Long::sum);
                }
                for (Map.Entry<UUID, SellContract.BidEscrow> bid : sc.getBidEscrows().entrySet()) {
                    expected.computeIfAbsent(bid.getKey(), k -> new TreeMap<>())
                            .merge(currency, (long) bid.getValue().total(), Long::sum);
                }
            } else if (sc.getEscrowedCourierCost() > 0) {
                expected.computeIfAbsent(sc.getWinningTownId(), k -> new TreeMap<>())
                        .merge(currency, (long) sc.getEscrowedCourierCost(), Long::sum);
            }
        }
        List<String> violations = new ArrayList<>();
        for (Town town : towns) {
            Map<String, Long> want = expected.getOrDefault(town.getId(), Map.of());
            java.util.Set<String> ids = new java.util.TreeSet<>(want.keySet());
            ids.addAll(town.getEscrowedResources().keySet());
            for (String id : ids) {
                long held = town.getEscrowResourceCount(id);
                long owed = want.getOrDefault(id, 0L);
                if (held != owed) {
                    violations.add(town.getName() + " holds " + held + " " + id + " in escrow, open auctions account for "
                            + owed);
                }
            }
        }
        return ProductionReport.Check.of("escrow_matches_open_contracts", violations,
                "every escrowed unit belongs to a still-open auction");
    }

    private static void boot() {
        if (booted) {
            return;
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        booted = true;
    }

    private static void copyBundledCsvs(Path directory) throws IOException {
        Files.createDirectories(directory);
        for (String name : List.of("items.csv", "productions.csv", "upgrades.csv", "biomes.csv")) {
            String resource = "/assets/businesscraft/config/" + name;
            try (InputStream in = ProductionSimulation.class.getResourceAsStream(resource)) {
                if (in == null) {
                    throw new IOException("Missing bundled " + resource);
                }
                Files.copy(in, directory.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private static double doubleProperty(String key, double fallback) {
        String raw = System.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        return Double.parseDouble(raw.trim());
    }

    private static long longProperty(String key, long fallback) {
        String raw = System.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        return Long.parseLong(raw.trim());
    }

    private static Map<String, ?> copyMap(Class<?> owner, String fieldName) {
        return RegistryFields.get(owner, fieldName);
    }

    private static void restoreMap(Class<?> owner, String fieldName, Map<String, ?> saved) {
        RegistryFields.set(owner, fieldName, saved);
    }

    private static Map<String, List<?>> copyKitMap() {
        return RegistryFields.get(BiomeRegistry.class, "GEN_KITS");
    }

    private static void restoreKitMap(Map<String, List<?>> saved) {
        RegistryFields.set(BiomeRegistry.class, "GEN_KITS", saved);
    }

    private static List<?> copyTagKits() {
        return RegistryFields.get(BiomeRegistry.class, "TAG_KITS");
    }

    private static void restoreTagKits(List<?> saved) {
        RegistryFields.set(BiomeRegistry.class, "TAG_KITS", saved);
    }

    private static List<?> copyGlobalKits() {
        return RegistryFields.get(BiomeRegistry.class, "GLOBAL_KITS");
    }

    private static void restoreGlobalKits(List<?> saved) {
        RegistryFields.set(BiomeRegistry.class, "GLOBAL_KITS", saved);
    }

    private static void deleteTree(Path root) {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (var walk = Files.walk(root)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // A leftover temp file does not change the simulation result.
                }
            });
        } catch (IOException ignored) {
            // Same as above.
        }
    }

    private static final class SimPlatform implements PlatformHelper {
        private final Path configDir;

        private SimPlatform(Path configDir) {
            this.configDir = configDir;
        }

        @Override
        public String getModId() {
            return "businesscraft";
        }

        @Override
        public boolean isClientSide() {
            return false;
        }

        @Override
        public boolean isServerSide() {
            return true;
        }

        @Override
        public String getPlatformName() {
            return "simulation";
        }

        @Override
        public Path getConfigDirectory() {
            return configDir;
        }
    }

    private static final class SimRegistry implements RegistryHelper {
        @Override
        public <T extends Block> java.util.function.Supplier<T> registerBlock(String name, java.util.function.Supplier<T> block) {
            return () -> null;
        }

        @Override
        public <T extends Item> java.util.function.Supplier<T> registerBlockItem(String name,
                java.util.function.Supplier<? extends Block> block) {
            return () -> null;
        }

        @Override
        public <T extends EntityType<?>> java.util.function.Supplier<T> registerEntityType(String name,
                java.util.function.Supplier<T> entityType) {
            return () -> null;
        }

        @Override
        public <T extends BlockEntityType<?>> java.util.function.Supplier<T> registerBlockEntityType(String name,
                java.util.function.Supplier<T> blockEntityType) {
            return () -> null;
        }

        @Override
        public <T extends MenuType<?>> java.util.function.Supplier<T> registerMenuType(String name,
                java.util.function.Supplier<T> menuType) {
            return () -> null;
        }

        @Override
        public <T extends AbstractContainerMenu> java.util.function.Supplier<MenuType<T>> registerExtendedMenuType(
                String name, RegistryHelper.MenuFactory<T> factory) {
            return () -> null;
        }

        @Override
        public Item getItem(ResourceLocation location) {
            return location == null ? null : BuiltInRegistries.ITEM.get(location);
        }

        @Override
        public ResourceLocation getItemKey(Item item) {
            return item == null ? null : BuiltInRegistries.ITEM.getKey(item);
        }

        @Override
        public Iterable<Item> getItems() {
            return BuiltInRegistries.ITEM;
        }
    }
}
