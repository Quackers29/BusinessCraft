package com.quackers29.businesscraft.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Debounced reloads, driven by a hand-cranked scheduler instead of file-system events and
 * wall-clock waits.
 */
class ConfigurationServiceTest {

    @TempDir
    Path dir;

    private final List<FutureTask<?>> scheduled = new ArrayList<>();
    private final List<Long> delays = new ArrayList<>();

    private ConfigurationService service() {
        return new ConfigurationService((task, delay) -> {
            FutureTask<?> future = new FutureTask<>(task, null);
            scheduled.add(future);
            delays.add(delay);
            return future;
        });
    }

    /** Fires every timer that has not been cancelled. */
    private void elapse() {
        List<FutureTask<?>> due = List.copyOf(scheduled);
        scheduled.clear();
        due.forEach(FutureTask::run);
    }

    @Test
    void aBurstOfChangesReloadsOnceAfterTheLast_andLaterChangesReloadAgain() throws IOException {
        Path file = Files.writeString(dir.resolve("burst.toml"), "a = 1\n");
        ConfigurationService service = service();
        try {
            AtomicInteger reloads = new AtomicInteger();
            assertTrue(service.registerConfiguration("burst", file, path -> reloads.incrementAndGet()).isEmpty());

            for (int i = 0; i < 4; i++) {
                service.scheduleReload("burst");
            }
            assertEquals(4, scheduled.size());
            assertEquals(3, scheduled.stream().filter(FutureTask::isCancelled).count(),
                    "every change restarts the quiet period");
            assertEquals((long) ConfigurationService.RELOAD_DEBOUNCE_MILLIS, delays.get(delays.size() - 1));

            elapse();
            assertEquals(1, reloads.get(), "only one reload per burst");

            service.scheduleReload("burst");
            elapse();
            assertEquals(2, reloads.get(), "a later edit reloads again");
        } finally {
            service.shutdown();
        }
    }

    @Test
    void severalFilesShareOneReload_andUnwatchedNeighboursAreIgnored() throws IOException {
        Path first = dir.resolve("first.csv");
        Path second = dir.resolve("second.csv");
        ConfigurationService service = service();
        try {
            List<Path> reloads = new ArrayList<>();
            assertTrue(service.registerFiles("group", List.of(first, second), reloads::add).isEmpty(),
                    "files may be missing for now");

            service.fileChanged(dir.resolve("other.csv"), StandardWatchEventKinds.ENTRY_MODIFY);
            assertTrue(scheduled.isEmpty());

            service.fileChanged(first, StandardWatchEventKinds.ENTRY_DELETE);
            service.fileChanged(second, StandardWatchEventKinds.ENTRY_MODIFY);
            elapse();
            assertEquals(List.of(second), reloads);
        } finally {
            service.shutdown();
        }
    }

    @Test
    void theTomlAndEveryCsvFileAreWatched() throws IOException {
        Files.createDirectories(dir.resolve("businesscraft"));
        ConfigurationService service = service();
        try {
            ConfigLoader.registerWithHotReload(service, dir);

            List<Path> watched = new ArrayList<>();
            watched.add(dir.resolve("businesscraft.toml"));
            for (String csv : List.of("items.csv", "productions.csv", "upgrades.csv", "biomes.csv",
                    "tourist_trades.csv")) {
                watched.add(dir.resolve("businesscraft").resolve(csv));
            }
            for (Path file : watched) {
                service.fileChanged(file, StandardWatchEventKinds.ENTRY_MODIFY);
                assertEquals(1, scheduled.size(), file.toString());
                scheduled.clear();
            }
            assertEquals(1, service.getRegisteredConfigurationCount());
        } finally {
            service.shutdown();
        }
    }

    /** A new bundled CSV must be added to the watched list. */
    @Test
    void everyBundledCsvIsInTheFileList() throws Exception {
        Path bundled = Path.of(ConfigLoader.class.getResource(CsvConfig.BUNDLED_CONFIG_DIR + "items.csv").toURI())
                .getParent();
        try (Stream<Path> files = Files.list(bundled)) {
            assertEquals(files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".csv")).sorted().toList(),
                    CsvConfig.FILE_NAMES.stream().sorted().toList());
        }
    }

    @Test
    void unknownConfigurationsAreNeverScheduled() {
        ConfigurationService service = service();
        try {
            service.scheduleReload("missing");
            assertTrue(scheduled.isEmpty());
        } finally {
            service.shutdown();
        }
    }

    /** The one test that goes through the real watch thread and executor. */
    @Test
    void aFileEditReachesTheReloadCallback() throws Exception {
        Path file = Files.writeString(dir.resolve("watched.toml"), "a = 1\n");
        ConfigurationService service = new ConfigurationService();
        try {
            CompletableFuture<Path> reloaded = new CompletableFuture<>();
            assertTrue(service.registerConfiguration("watched", file, reloaded::complete).isEmpty());

            Files.writeString(file, "a = 2\n");
            assertEquals(file, reloaded.get(20, TimeUnit.SECONDS));
        } finally {
            service.shutdown();
        }
    }
}
