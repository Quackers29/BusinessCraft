package com.quackers29.businesscraft.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** MA.6: keeps Minecraft types from creeping back into the decoupled domain model. */
class DomainImportCleanlinessTest {
    private static final Path ROOT = Path.of("src/main/java/com/quackers29/businesscraft");

    private static List<Path> sources(String relative) throws IOException {
        try (Stream<Path> files = Files.walk(ROOT.resolve(relative))) {
            List<Path> found = files.filter(p -> p.toString().endsWith(".java")).toList();
            assertFalse(found.isEmpty(), relative);
            return found;
        }
    }

    private static void assertAbsent(Pattern forbidden, List<Path> files) throws IOException {
        List<String> offenders = new ArrayList<>();
        for (Path file : files) {
            if (forbidden.matcher(Files.readString(file)).find()) {
                offenders.add(ROOT.relativize(file).toString());
            }
        }
        assertEquals(List.of(), offenders, "must not mention " + forbidden);
    }

    @Test
    void domainPackagesNameItemsByIdOnly() throws IOException {
        List<Path> files = new ArrayList<>();
        for (String domain : new String[] { "town", "economy", "contract", "production" }) {
            files.addAll(sources(domain));
        }
        assertAbsent(Pattern.compile("net\\.minecraft\\.world\\.item\\.(Item\\b|Items\\b|\\*)"), files);
    }

    @Test
    void classesWithExtractedCodecsDoNotUseNbt() throws IOException {
        List<Path> files = new ArrayList<>(sources("town/components"));
        for (String file : new String[] { "town/Town.java", "town/data/PlatformManager.java",
                "contract/Contract.java", "contract/SellContract.java", "economy/GlobalMarket.java",
                "platform/Platform.java", "platform/PlatformLearnedRoutes.java" }) {
            files.add(ROOT.resolve(file));
        }
        assertAbsent(Pattern.compile("net\\.minecraft\\.nbt"), files);
    }

    @Test
    void pureClassesDoNotUseMinecraftAtAll() throws IOException {
        List<Path> files = new ArrayList<>(sources("core"));
        for (String file : new String[] { "contract/Contract.java", "contract/SellContract.java",
                "economy/GlobalMarket.java", "economy/GraphCategory.java", "economy/GraphHistory.java",
                "economy/GraphHistorySampler.java", "economy/GraphMetric.java", "economy/HistoryTime.java",
                "economy/TieredHistoryBuffer.java", "economy/TownGraphMetrics.java", "economy/PriceHistoryBuffer.java",
                "economy/ResourceType.java", "platform/Platform.java",
                "platform/PlatformLearnedRoutes.java", "town/components/TownResources.java",
                "town/components/FractionalCarry.java", "town/components/TownEconomyComponent.java",
                "ui/screens/town/MarketGraphMath.java" }) {
            files.add(ROOT.resolve(file));
        }
        assertAbsent(Pattern.compile("net\\.minecraft"), files);
    }

    @Test
    void configHoldersAreFreeOfMinecraftAndTheTomlLibrary() throws IOException {
        List<Path> files = new ArrayList<>();
        for (String holder : new String[] { "ConfigDomain", "ConfigReader", "ConfigWriter", "DomainConfigs",
                "GeneralConfig", "PlatformConfig", "TouristConfig", "EconomyConfig", "ContractConfig",
                "ProductionConfig", "ResearchConfig", "NetworkConfig", "VisualizationConfig" }) {
            files.add(ROOT.resolve("config/" + holder + ".java"));
        }
        assertAbsent(Pattern.compile("net\\.minecraft|nightconfig|ConfigLoader\\."), files);
    }

    @Test
    void domainPackagesReadSettingsFromTheHoldersOnly() throws IOException {
        List<Path> files = new ArrayList<>();
        for (String domain : new String[] { "town", "economy", "contract", "production" }) {
            files.addAll(sources(domain));
        }
        assertAbsent(Pattern.compile("nightconfig|\\bConfigLoader\\b"), files);
    }
}
