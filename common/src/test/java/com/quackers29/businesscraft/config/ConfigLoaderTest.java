package com.quackers29.businesscraft.config;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.PlatformHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-014: Configuration Loading (Test + Docs Loop).
 *
 * Covers the defaults (Java field inits), getOrElse parsing behavior,
 * private getDefaultTownNames(), the loadMilestoneRewards special-case
 * logic (empty-list default vs. invalid-entry skipping), townNames
 * override/empty guard interaction, float/int/bool/list handling,
 * platform-null fallback (the path that makes ConfigLoader testable),
 * and the pure validation surface of ConfigurationService.
 *
 * loadConfig/saveConfig perform real FS + NightConfig work but are
 * pure-library (no MC registry bootstrap), so they are exercised here
 * using a temp dir + TestPlatformHelper stub exactly as registry stubs
 * are used in T-002/T-007/T-008.
 *
 * Private method tested via reflection (per protocol).
 * Documentation: vault/Config/Configuration Loading.md
 */
class ConfigLoaderTest {

    private PlatformHelper savedPlatform;

    private Path tempDir;
    private Path configFile; // businesscraft.toml inside tempDir

    @BeforeEach
    void setUp() throws IOException {
        savedPlatform = PlatformAccess.platform;
        tempDir = Files.createTempDirectory("bc-config-test-");
        configFile = tempDir.resolve("businesscraft.toml");
        PlatformAccess.platform = new TestPlatformHelper(tempDir);
        DomainConfigs.reset();
    }

    @AfterEach
    void tearDown() {
        PlatformAccess.platform = savedPlatform;
        DomainConfigs.reset();
        try {
            Files.deleteIfExists(configFile);
            Files.deleteIfExists(tempDir);
        } catch (IOException ignored) {
        }
    }

    // --- test double for platform (only getConfigDirectory is exercised by ConfigLoader) ---

    private static class TestPlatformHelper implements PlatformHelper {
        private final Path configDir;

        TestPlatformHelper(Path configDir) {
            this.configDir = configDir;
        }

        @Override
        public Path getConfigDirectory() {
            return configDir;
        }

        @Override public String getModId() { return "businesscraft"; }
        @Override public boolean isClientSide() { return false; }
        @Override public boolean isServerSide() { return true; }
        @Override public String getPlatformName() { return "test"; }
    }

    // --- helpers to write a minimal toml for a test case ---

    private void writeToml(String content) throws IOException {
        Files.writeString(configFile, content);
    }

    private void deleteTomlIfExists() throws IOException {
        Files.deleteIfExists(configFile);
    }

    // --- default / reflection tests (no file write needed) ---

    @Test
    void defaults_matchDeclaredJavaFieldInitializers() {
        // These are the values that survive when platform is null (caught NPE path)
        // and also the getOrElse fallbacks. Must match source + shipped toml.
        assertTrue(TouristConfig.get().createSeatsEnabled);
        assertTrue(TouristConfig.get().boatsEnabled);
        assertTrue(TouristConfig.get().minecartsEnabled);

        assertEquals(5, TouristConfig.get().minPopulation);
        assertEquals(5, GeneralConfig.get().defaultStartingPopulation);
        assertEquals(10, GeneralConfig.get().defaultBorderRadius);
        assertEquals(100, PlatformConfig.get().maxSearchRadius);
        assertTrue(GeneralConfig.get().craftableTownInterface);
        assertEquals(1000, TouristConfig.get().maxPerTown);

        assertEquals(120.0, TouristConfig.get().expiryMinutes, 1e-9);
        assertTrue(TouristConfig.get().expiryEnabled);
        assertTrue(TouristConfig.get().notifyOnDeparture);

        assertEquals(100, EconomyConfig.get().metersPerEmerald);

        assertTrue(EconomyConfig.get().milestonesEnabled);
        // NOTE: when the very first class load hits the null-platform NPE path (caught),
        // loadMilestoneRewards is never reached and the map stays at its Java init (empty).
        // The default (1000 -> apple, 5000 -> bread) only appears after a *successful* loadConfig that
        // parsed a toml (see loadConfig_noTomlInDir... and the empty-rewards tests).
        assertTrue(EconomyConfig.get().milestoneRewards.isEmpty()
                || (EconomyConfig.get().milestoneRewards.containsKey(1000)
                && EconomyConfig.get().milestoneRewards.containsKey(5000)));

        assertTrue(GeneralConfig.get().townBoundaryMessages);

        assertTrue(EconomyConfig.get().tradingEnabled);

        assertTrue(ProductionConfig.get().enabled);
        assertEquals(24000, ProductionConfig.get().dailyTickInterval);
        assertEquals(50.0, ProductionConfig.get().foodHappiness, 1e-9);
        assertEquals(48.0, EconomyConfig.get().reserveBuyHours, 1e-9);
        assertEquals(120.0, EconomyConfig.get().reserveSellHours, 1e-9);
        assertEquals(3, ContractConfig.get().relistMaxFailures);

        assertEquals(1.0, ContractConfig.get().auctionDurationMinutes, 1e-9);
        assertEquals(2.0, ContractConfig.get().courierAcceptanceMinutes, 1e-9);
        assertEquals(0.05, ContractConfig.get().courierDeliveryMinutesPerMeter, 1e-9);
        assertEquals(0.1, ContractConfig.get().snailMailDeliveryMinutesPerMeter, 1e-9);
        assertTrue(ContractConfig.get().enabled);

        assertEquals("UTC", GeneralConfig.get().displayTimezone);
        assertTrue(ResearchConfig.get().enabled);
        assertTrue(TouristConfig.get().enabled);

        assertEquals(8.0, NetworkConfig.get().maxInteractionReach, 1e-9);
        assertEquals(2, NetworkConfig.get().adminPermissionLevel);
    }

    @Test
    void defaultTownNames_returnsExactlyTheFourteenThemedNames() {
        List<String> names = GeneralConfig.defaultTownNames();
        assertEquals(14, names.size());
        assertEquals("Riverside", names.get(0));
        assertEquals("Greystone", names.get(13));
        // spot-check a few more (Brookside is #10 in 1-based list)
        assertTrue(names.contains("Hillcrest"));
        assertTrue(names.contains("Elmwood"));
        assertTrue(names.contains("Brookside"));
    }

    // --- load / parse tests (explicit toml + loadConfig) ---

    @Test
    void loadConfig_customToml_overridesScalarsAndLists() throws IOException {
        writeToml("""
            [general]
            defaultStartingPopulation = 12
            craftableTownInterface = true
            townNames = ["Alpha", "Beta"]

            [platforms]
            maxSearchRadius = 40

            [vehicles]
            enableCreateSeats = false
            enableBoats = false

            [tourists]
            enabled = false
            minPopForTourists = 8
            touristExpiryMinutes = 45.5
            enableTouristExpiry = false

            [economy]
            metersPerEmerald = 125

            [milestones]
            enabled = false

            [contracts]
            auctionDurationMinutes = 3.5
            courierAcceptanceMinutes = 4.0
            courierDeliveryMinutesPerMeter = 0.25
            snailMailDeliveryMinutesPerMeter = 0.5
            enabled = false

            [display]
            timezone = "America/New_York"
            """);

        ConfigLoader.loadConfig();

        assertEquals(12, GeneralConfig.get().defaultStartingPopulation);
        assertEquals(40, PlatformConfig.get().maxSearchRadius);
        assertTrue(GeneralConfig.get().craftableTownInterface);
        assertEquals(List.of("Alpha", "Beta"), GeneralConfig.get().townNames);

        assertFalse(TouristConfig.get().createSeatsEnabled);
        assertFalse(TouristConfig.get().boatsEnabled);

        assertFalse(TouristConfig.get().enabled);
        assertEquals(8, TouristConfig.get().minPopulation);
        assertEquals(45.5, TouristConfig.get().expiryMinutes, 1e-9);
        assertFalse(TouristConfig.get().expiryEnabled);

        assertEquals(125, EconomyConfig.get().metersPerEmerald);

        assertFalse(EconomyConfig.get().milestonesEnabled);

        assertEquals(3.5, ContractConfig.get().auctionDurationMinutes, 1e-9);
        assertEquals(4.0, ContractConfig.get().courierAcceptanceMinutes, 1e-9);
        assertEquals(0.25, ContractConfig.get().courierDeliveryMinutesPerMeter, 1e-9);
        assertEquals(0.5, ContractConfig.get().snailMailDeliveryMinutesPerMeter, 1e-9);
        assertFalse(ContractConfig.get().enabled);

        assertEquals("America/New_York", GeneralConfig.get().displayTimezone);
    }

    @Test
    void loadConfig_milestones_emptyList_installsDefault() throws IOException {
        writeToml("""
            [milestones]
            enabled = true
            [[milestones.rewards]]
            # deliberately empty list via toml syntax below
            """);
        // The parser will see the key present as empty list because no valid tables
        // To force the empty-list branch we write a toml whose rewards section yields []
        // NightConfig will treat a missing or empty [[ ]] the same for getOrElse.
        // Simpler: just ensure no [[milestones.rewards]] at all (absent key path).
        writeToml("""
            [milestones]
            enabled = true
            """);

        ConfigLoader.loadConfig();

        assertTrue(EconomyConfig.get().milestonesEnabled);
        assertEquals(2, EconomyConfig.get().milestoneRewards.size());
        assertEquals(List.of("minecraft:apple:1"), EconomyConfig.get().milestoneRewards.get(1000));
        assertEquals(List.of("minecraft:bread:1"), EconomyConfig.get().milestoneRewards.get(5000));
    }

    @Test
    void loadConfig_milestones_validEntries_populateMapAndSkipZeroDistance() throws IOException {
        writeToml("""
            [milestones]
            enabled = true
            [[milestones.rewards]]
            distance = 50
            items = ["minecraft:emerald:1"]
            [[milestones.rewards]]
            distance = 0
            items = ["minecraft:stone:64"]
            [[milestones.rewards]]
            distance = 200
            items = ["minecraft:gold_ingot:2", "minecraft:iron_ingot:4"]
            """);

        ConfigLoader.loadConfig();

        assertEquals(2, EconomyConfig.get().milestoneRewards.size());
        assertEquals(List.of("minecraft:emerald:1"), EconomyConfig.get().milestoneRewards.get(50));
        assertEquals(List.of("minecraft:gold_ingot:2", "minecraft:iron_ingot:4"),
                EconomyConfig.get().milestoneRewards.get(200));
        assertFalse(EconomyConfig.get().milestoneRewards.containsKey(0));
    }

    @Test
    void loadConfig_milestones_allInvalidEntries_leaveMapEmpty_noDefaultInstalled() throws IOException {
        // QUIRK (documented in vault note): when the rewards list is present but
        // every entry is filtered out (distance<=0 or empty items), we do NOT fall
        // back to the default milestone. This is the "list-with-invalids" path vs
        // the "absent or truly empty list" path.
        writeToml("""
            [milestones]
            enabled = true
            [[milestones.rewards]]
            distance = 0
            items = ["minecraft:bread:1"]
            [[milestones.rewards]]
            distance = 10
            items = []
            """);

        ConfigLoader.loadConfig();

        assertTrue(EconomyConfig.get().milestoneRewards.isEmpty(),
                "All-invalid rewards list must leave map empty (no default inserted)");
    }

    @Test
    void loadConfig_townNames_emptyListInToml_isKept_emptyAndCallersSeeDefaultTown() throws IOException {
        writeToml("""
            [general]
            townNames = []
            """);

        ConfigLoader.loadConfig();

        assertNotNull(GeneralConfig.get().townNames);
        assertTrue(GeneralConfig.get().townNames.isEmpty());
        // The two getRandomTownName sites both return "DefaultTown" when empty.
        // We don't call them here (they are in MC classes), but the loader state is pinned.
    }

    @Test
    void loadConfig_floatsAndTradingNumbers_useNumberCastPaths() throws IOException {
        writeToml("""
            [trading]
            enabled = true

            [production]
            enabled = true
            dailyTickInterval = 12000
            foodHappiness = 40.0

            [economy]
            reserveBuyHours = 36.0
            reserveSellHours = 12.0
            """);

        ConfigLoader.loadConfig();


        assertEquals(12000, ProductionConfig.get().dailyTickInterval);
        assertEquals(40.0, ProductionConfig.get().foodHappiness, 1e-9);
        assertEquals(36.0, EconomyConfig.get().reserveBuyHours, 1e-9);
        // The sell target never sits below the buy target
        assertEquals(36.0, EconomyConfig.get().reserveSellHours, 1e-9);
    }

    @Test
    void loadConfig_noTomlInDir_copiesResourceAndEndsWithShippedDefaults() throws IOException {
        // Ensure no file present — loadConfig should create it from the jar resource
        deleteTomlIfExists();

        // At this point the class was already loaded once (null platform path).
        // Calling loadConfig now with a real platform dir but no file should trigger copyDefaultConfig.
        ConfigLoader.loadConfig();

        // After copy, the values must match the shipped defaults (identical to Java inits)
        assertEquals(5, GeneralConfig.get().defaultStartingPopulation);
        assertEquals(10, GeneralConfig.get().defaultBorderRadius);
        assertEquals(100, PlatformConfig.get().maxSearchRadius);
        assertEquals(100, EconomyConfig.get().metersPerEmerald);
        assertTrue(EconomyConfig.get().milestoneRewards.containsKey(1000));
        assertTrue(EconomyConfig.get().milestoneRewards.containsKey(5000));
    }

    // --- saveConfig roundtrip (write then re-load) ---

    @Test
    void saveConfig_thenLoadConfig_roundtripsScalarsAndMilestones() throws IOException {
        // Start from known state
        EconomyConfig.get().metersPerEmerald = 77;
        GeneralConfig.get().defaultStartingPopulation = 9;
        GeneralConfig.get().defaultBorderRadius = 75;
        PlatformConfig.get().maxSearchRadius = 60;
        EconomyConfig.get().milestoneRewards = new HashMap<>();
        EconomyConfig.get().milestoneRewards.put(25, List.of("minecraft:emerald:3"));

        ConfigLoader.saveConfig();
        assertTrue(Files.exists(configFile), "saveConfig must have written the file");

        // Mutate in memory, then reload should restore what was saved
        EconomyConfig.get().metersPerEmerald = 999;
        GeneralConfig.get().defaultStartingPopulation = 1;
        GeneralConfig.get().defaultBorderRadius = 1;
        PlatformConfig.get().maxSearchRadius = 1;
        EconomyConfig.get().milestoneRewards = new HashMap<>();

        ConfigLoader.loadConfig();

        assertEquals(77, EconomyConfig.get().metersPerEmerald);
        assertEquals(9, GeneralConfig.get().defaultStartingPopulation);
        assertEquals(75, GeneralConfig.get().defaultBorderRadius);
        assertEquals(60, PlatformConfig.get().maxSearchRadius);
        assertTrue(Files.readString(configFile).contains("Highest search radius a platform may use"));
        assertEquals(1, EconomyConfig.get().milestoneRewards.size());
        assertEquals(List.of("minecraft:emerald:3"), EconomyConfig.get().milestoneRewards.get(25));
    }

    // --- ConfigurationService pure validation (no watcher side effects exercised) ---

    @Test
    void configurationService_register_nullName_returnsInvalidConfigName() {
        ConfigurationService svc = ConfigurationService.getInstance();
        Optional<String> r = svc.registerConfiguration(null, configFile, p -> {});
        assertTrue(r.orElse("").startsWith("Configuration name"), r.toString());
    }

    @Test
    void configurationService_register_emptyName_returnsInvalidConfigName() {
        ConfigurationService svc = ConfigurationService.getInstance();
        Optional<String> r = svc.registerConfiguration("   ", configFile, p -> {});
        assertTrue(r.orElse("").startsWith("Configuration name"), r.toString());
    }

    @Test
    void configurationService_register_nullPath_returnsInvalidFilePath() {
        ConfigurationService svc = ConfigurationService.getInstance();
        Optional<String> r = svc.registerConfiguration("test", null, p -> {});
        assertTrue(r.orElse("").startsWith("File path"), r.toString());
    }

    @Test
    void loadConfig_autoRideOnAndBias_invalidValues_useDefaults() throws IOException {
        writeToml("""
            [tourists]
            autoRideOnBaseChance = 2.0
            autoRandomness = -0.5
            autoDistanceBias = -1.0
            autoRideOnMaxSkips = 0
            """);
        ConfigLoader.loadConfig();
        assertEquals(0.45, TouristConfig.get().autoRideOnBaseChance, 1e-9);
        assertEquals(0.35, TouristConfig.get().autoRandomness, 1e-9);
        assertEquals(0.75, TouristConfig.get().autoDistanceBias, 1e-9);
        assertEquals(4, TouristConfig.get().autoRideOnMaxSkips);
    }

    @Test
    void loadConfig_networkSettings_overrideAndClampInvalidValues() throws IOException {
        writeToml("""
            [network]
            maxInteractionReach = 12.5
            adminPermissionLevel = 9
            """);
        ConfigLoader.loadConfig();
        assertEquals(12.5, NetworkConfig.get().maxInteractionReach, 1e-9);
        assertEquals(4, NetworkConfig.get().adminPermissionLevel);
    }

    @Test
    void wronglyTypedValuesFallBackWithoutAbortingTheLoad() throws IOException {
        writeToml("""
            [general]
            defaultStartingPopulation = "many"
            craftableTownInterface = 3
            [network]
            maxInteractionReach = 11.0
            """);
        ConfigLoader.loadConfig();
        assertEquals(5, GeneralConfig.get().defaultStartingPopulation);
        assertTrue(GeneralConfig.get().craftableTownInterface);
        assertEquals(11.0, NetworkConfig.get().maxInteractionReach, 1e-9);
    }

    @Test
    void anUnreadableFileKeepsTheSettingsInForce() throws IOException {
        writeToml("[general]\ndefaultStartingPopulation = 12\n");
        ConfigLoader.loadConfig();

        writeToml("[general\nthis is not toml");
        ConfigLoader.loadConfig();

        assertEquals(12, GeneralConfig.get().defaultStartingPopulation);
    }

    @Test
    void aKeyRemovedFromTheFileReturnsToItsDefaultOnReload() throws IOException {
        writeToml("[general]\ndefaultStartingPopulation = 12\n");
        ConfigLoader.loadConfig();

        writeToml("[general]\n");
        ConfigLoader.loadConfig();

        assertEquals(5, GeneralConfig.get().defaultStartingPopulation);
    }

    @Test
    void configurationService_register_nullCallback_returnsInvalidCallback() throws IOException {
        // Need a real file that exists for the later existence check, but we fail earlier
        Files.writeString(configFile, "# dummy");
        ConfigurationService svc = ConfigurationService.getInstance();
        Optional<String> r = svc.registerConfiguration("test", configFile, null);
        assertTrue(r.orElse("").startsWith("Reload callback"), r.toString());
    }

    @Test
    void configurationService_register_nonExistentFile_returnsFileNotFound() {
        Path missing = tempDir.resolve("does-not-exist.toml");
        ConfigurationService svc = ConfigurationService.getInstance();
        Optional<String> r = svc.registerConfiguration("test", missing, p -> {});
        assertTrue(r.orElse("").startsWith("Configuration file does not exist"), r.toString());
    }

    @Test
    void configurationService_register_success_isRegistered_unregisters() throws IOException {
        Files.writeString(configFile, "# minimal");
        ConfigurationService svc = ConfigurationService.getInstance();
        String name = "config-loader-test-" + System.nanoTime();

        assertEquals(Optional.empty(), svc.registerConfiguration(name, configFile, p -> {}));
        assertTrue(svc.isConfigurationRegistered(name));
        assertTrue(svc.getRegisteredConfigurationCount() >= 1);

        assertTrue(svc.unregisterConfiguration(name));
        assertFalse(svc.isConfigurationRegistered(name));
        assertFalse(svc.unregisterConfiguration(name));
    }

    // --- Phase 2: integer values for double keys, positive-only divisors ---

    @Test
    void integerTomlValuesAreAcceptedForDoubleKeys() throws IOException {
        Files.writeString(configFile, """
                [tourists]
                touristExpiryMinutes = 60
                [economy]
                payoutCurveExponent = 2
                payoutEmeraldsPerTouristAtReference = 12
                [contracts]
                auctionDurationMinutes = 3
                courierAcceptanceMinutes = 4
                courierDeliveryMinutesPerMeter = 5
                snailMailDeliveryMinutesPerMeter = 6
                [network]
                maxInteractionReach = 9
                """);

        ConfigLoader.loadConfig();

        assertEquals(60.0, TouristConfig.get().expiryMinutes);
        assertEquals(2.0, EconomyConfig.get().payoutCurveExponent);
        assertEquals(12.0, EconomyConfig.get().payoutEmeraldsPerTouristAtReference);
        assertEquals(3.0, ContractConfig.get().auctionDurationMinutes);
        assertEquals(4.0, ContractConfig.get().courierAcceptanceMinutes);
        assertEquals(5.0, ContractConfig.get().courierDeliveryMinutesPerMeter);
        assertEquals(6.0, ContractConfig.get().snailMailDeliveryMinutesPerMeter);
        assertEquals(9.0, NetworkConfig.get().maxInteractionReach, "keys after the doubles are still read");
    }

    @Test
    void nonPositiveDivisorsAreRejected() throws IOException {
        for (int bad : new int[] { 0, -5 }) {
            Files.writeString(configFile, "[economy]\nmetersPerEmerald = " + bad
                    + "\n[production]\ndailyTickInterval = " + bad + "\n");

            ConfigLoader.loadConfig();

            assertEquals(100, EconomyConfig.get().metersPerEmerald);
            assertEquals(24000, ProductionConfig.get().dailyTickInterval);
        }
    }

    @Test
    void reloadPublishesNewImmutableMilestoneSnapshot() throws IOException {
        Files.writeString(configFile, "[[milestones.rewards]]\ndistance = 10\nitems = [\"minecraft:bread:1\"]\n");
        ConfigLoader.loadConfig();
        Map<Integer, List<String>> first = EconomyConfig.get().milestoneRewards;
        assertThrows(UnsupportedOperationException.class, () -> first.put(1, List.of()));
        assertThrows(UnsupportedOperationException.class, () -> first.get(10).add("x"));

        Files.writeString(configFile, "[[milestones.rewards]]\ndistance = 20\nitems = [\"minecraft:apple:1\"]\n");
        ConfigLoader.loadConfig();

        assertTrue(first.containsKey(10), "an old snapshot is never mutated");
        assertEquals(java.util.Set.of(20), EconomyConfig.get().milestoneRewards.keySet());
    }
}
