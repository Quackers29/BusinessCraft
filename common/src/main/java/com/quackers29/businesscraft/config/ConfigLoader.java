package com.quackers29.businesscraft.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/**
 * The TOML adapter: reads and writes {@code businesscraft.toml} with NightConfig and fills the domain
 * holders listed in {@link DomainConfigs}. Settings are read from those holders, not from here.
 */
public class ConfigLoader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String CONFIG_FILE_NAME = "businesscraft.toml";
    private static final String DEFAULT_CONFIG_RESOURCE = "/assets/businesscraft/config/businesscraft.toml";
    private static final String WATCH_NAME = "businesscraft-config";

    private ConfigLoader() {
    }

    /** Called once by each loader at startup: loads the config and starts watching it. */
    public static void initialize() {
        loadConfig();
        registerWithHotReload();
    }

    /** Stops the file watcher. Called when the dedicated server or the client shuts down. */
    public static void shutdownHotReload() {
        ConfigurationService.shutdownInstance();
    }

    private static void registerWithHotReload() {
        try {
            registerWithHotReload(ConfigurationService.getInstance(),
                    com.quackers29.businesscraft.api.PlatformAccess.platform.getConfigDirectory());
        } catch (Exception e) {
            LOGGER.warn("Failed to register configuration for hot-reloading: {}", e.getMessage());
        }
    }

    /**
     * Watches {@code businesscraft.toml} and every CSV file as one configuration, so edits to
     * several of them at once reload once.
     */
    static void registerWithHotReload(ConfigurationService service, Path configDir) {
        List<Path> files = new ArrayList<>();
        files.add(configDir.resolve(CONFIG_FILE_NAME));
        for (String csv : CsvConfig.FILE_NAMES) {
            files.add(configDir.resolve("businesscraft").resolve(csv));
        }
        service.registerFiles(WATCH_NAME, files,
                changed -> DomainConfigs.reloadExecutor().execute(ConfigLoader::loadConfig))
                .ifPresent(error -> LOGGER.warn("Failed to register configuration for hot-reloading: {}", error));
    }

    /**
     * What a load did.
     *
     * @param tomlLoaded     false when {@code businesscraft.toml} could not be read and the previous
     *                       settings stay in force
     * @param townsRefreshed loaded towns whose upgrade modifiers were recalculated
     */
    public record LoadResult(boolean tomlLoaded, int townsRefreshed) {
    }

    /**
     * Loads {@code businesscraft.toml} and the CSV files, then applies the new upgrade effects to
     * every loaded town. Problems are collected in {@link ValidationReport#current()}. Call it on
     * the server thread while a world is loaded.
     */
    public static LoadResult loadConfig() {
        String tomlError = null;
        List<String> tomlProblems = List.of();
        try {
            Path configFile = configFile();

            // Copy default config from resources if file doesn't exist
            if (!Files.exists(configFile)) {
                copyDefaultConfig(configFile);
            }

            try (CommentedFileConfig config = open(configFile)) {
                config.load();
                ConfigReader reader = new ConfigReader(key -> plain(config.get(key)));
                DomainConfigs.load(reader);
                tomlProblems = reader.problems();
            }
            com.quackers29.businesscraft.util.BCTimeUtils.setTimezone(GeneralConfig.get().displayTimezone);

            LOGGER.info("Loaded BusinessCraft configuration from {}", configFile);

        } catch (Exception e) {
            // The settings already in force (the defaults on first load) stay
            LOGGER.error("Failed to load config: {}", e.getMessage(), e);
            tomlError = String.valueOf(e.getMessage());
        } finally {
            applyRunOverrides();
        }

        ValidationReport report = ValidationReport.reset();
        if (tomlError != null) {
            report.error(CONFIG_FILE_NAME, "could not be loaded, so the previous settings stay: " + tomlError);
        }
        tomlProblems.forEach(problem -> report.warning(CONFIG_FILE_NAME, problem));

        int towns = 0;
        try {
            loadRegistries(report);
            towns = com.quackers29.businesscraft.town.TownManager.refreshAllModifiers();
        } catch (Exception e) {
            LOGGER.error("Failed to load the CSV config: {}", e.getMessage(), e);
            report.error("CSV config", "loading stopped: " + e);
        }
        return new LoadResult(tomlError == null, towns);
    }

    public static void saveConfig() {
        try {
            Path configFile = configFile();
            try (CommentedFileConfig config = open(configFile)) {
                DomainConfigs.save((key, value, comment) -> {
                    config.set(key, toToml(config, value));
                    config.setComment(key, comment);
                });
                config.save();
            }
            LOGGER.info("Saved BusinessCraft configuration to {}", configFile);
        } catch (Exception e) {
            LOGGER.error("Failed to save config: {}", e.getMessage(), e);
        }
    }

    private static Path configFile() throws IOException {
        Path configDir = com.quackers29.businesscraft.api.PlatformAccess.platform.getConfigDirectory();
        if (!Files.exists(configDir)) {
            Files.createDirectories(configDir);
        }
        return configDir.resolve(CONFIG_FILE_NAME);
    }

    private static CommentedFileConfig open(Path file) {
        return CommentedFileConfig.builder(file)
                .preserveInsertionOrder()
                .build();
    }

    /** NightConfig tables become plain maps, so the domain holders never see the TOML library. */
    private static Object plain(Object value) {
        if (value instanceof UnmodifiableConfig table) {
            Map<String, Object> map = new LinkedHashMap<>();
            table.valueMap().forEach((key, entry) -> map.put(key, plain(entry)));
            return map;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(ConfigLoader::plain).toList();
        }
        return value;
    }

    private static Object toToml(CommentedConfig parent, Object value) {
        if (value instanceof Map<?, ?> map) {
            CommentedConfig table = parent.createSubConfig();
            map.forEach((key, entry) -> table.set(String.valueOf(key), toToml(table, entry)));
            return table;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(entry -> toToml(parent, entry)).toList();
        }
        return value;
    }

    public static void saveConfig() {
        try {
            Path configFile = configFile();
            try (CommentedFileConfig config = open(configFile)) {
                DomainConfigs.save((key, value, comment) -> {
                    config.set(key, toToml(config, value));
                    config.setComment(key, comment);
                });
                config.save();
            }
            LOGGER.info("Saved BusinessCraft configuration to {}", configFile);
        } catch (Exception e) {
            LOGGER.error("Failed to save config: {}", e.getMessage(), e);
        }
    }

    private static Path configFile() throws IOException {
        Path configDir = com.quackers29.businesscraft.api.PlatformAccess.platform.getConfigDirectory();
        if (!Files.exists(configDir)) {
            Files.createDirectories(configDir);
        }
        return configDir.resolve(CONFIG_FILE_NAME);
    }

    private static CommentedFileConfig open(Path file) {
        return CommentedFileConfig.builder(file)
                .preserveInsertionOrder()
                .build();
    }

    /** NightConfig tables become plain maps, so the domain holders never see the TOML library. */
    private static Object plain(Object value) {
        if (value instanceof UnmodifiableConfig table) {
            Map<String, Object> map = new LinkedHashMap<>();
            table.valueMap().forEach((key, entry) -> map.put(key, plain(entry)));
            return map;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(ConfigLoader::plain).toList();
        }
        return value;
    }

    private static Object toToml(CommentedConfig parent, Object value) {
        if (value instanceof Map<?, ?> map) {
            CommentedConfig table = parent.createSubConfig();
            map.forEach((key, entry) -> table.set(String.valueOf(key), toToml(table, entry)));
            return table;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(entry -> toToml(parent, entry)).toList();
        }
        return value;
    }

    /**
     * System properties set for one process (the showcase launcher) win over the toml file
     * and are not written back, so the next run stays at the file's values.
     */
    private static void applyRunOverrides() {
        ProductionConfig production = ProductionConfig.get();
        production.enabled = flag("businesscraft.production.enabled", production.enabled);
        ResearchConfig.get().enabled = flag("businesscraft.research.enabled", ResearchConfig.get().enabled);
        ContractConfig.get().enabled = flag("businesscraft.contracts.enabled", ContractConfig.get().enabled);
        production.eventLog = flag("businesscraft.debug.productionEventLog", production.eventLog);
        String dir = System.getProperty("businesscraft.debug.productionEventLogDir");
        if (dir != null) {
            production.eventLogDir = dir;
        }
    }

    private static boolean flag(String key, boolean current) {
        String value = System.getProperty(key);
        return value == null ? current : Boolean.parseBoolean(value);
    }

    private static void copyDefaultConfig(Path targetPath) {
        try (InputStream is = ConfigLoader.class.getResourceAsStream(DEFAULT_CONFIG_RESOURCE)) {
            if (is != null) {
                Files.copy(is, targetPath);
                LOGGER.info("Created default configuration file: {}", targetPath);
            } else {
                LOGGER.warn("Default config resource not found, creating minimal config");
                saveConfig();
            }
        } catch (IOException e) {
            LOGGER.error("Failed to copy default config: {}", e.getMessage());
        }
    }

    private static void loadRegistries(ValidationReport report) {
        // Load registries for both integrated servers and display mapping
        com.quackers29.businesscraft.economy.ResourceRegistry.load();
        com.quackers29.businesscraft.production.ProductionRegistry.load();
        com.quackers29.businesscraft.production.UpgradeRegistry.load();
        com.quackers29.businesscraft.world.BiomeRegistry.load();
        com.quackers29.businesscraft.entity.TouristTradeCatalog.load();
        ConfigValidator.validate();
        if (!report.isClean()) {
            LOGGER.warn("CSV config validation found {}", report.summary());
        }
    }

    /**
     * Called by each loader when datapack tags have loaded or changed, which is after the CSV
     * files are first read.
     *
     * @param serverRegistries the server's registries, or null when a client received the tags
     */
    public static void onTagsLoaded(net.minecraft.core.RegistryAccess serverRegistries) {
        com.quackers29.businesscraft.economy.ResourceRegistry.refreshTags();
        if (serverRegistries != null) {
            com.quackers29.businesscraft.world.BiomeRegistry.bindRegistries(serverRegistries);
        }
    }
}
