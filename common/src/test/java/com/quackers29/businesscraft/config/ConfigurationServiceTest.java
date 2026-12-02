package com.quackers29.businesscraft.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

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
        int saved = ConfigLoader.configReloadDebounceMillis;
        ConfigurationService service = service();
        try {
            ConfigLoader.configReloadDebounceMillis = 1000;
            AtomicInteger reloads = new AtomicInteger();
            assertTrue(service.registerConfiguration("burst", file, path -> reloads.incrementAndGet()).isSuccess());

            for (int i = 0; i < 4; i++) {
                service.scheduleReload("burst");
            }
            assertEquals(4, scheduled.size());
            assertEquals(3, scheduled.stream().filter(FutureTask::isCancelled).count(),
                    "every change restarts the quiet period");
            assertEquals(1000L, delays.get(delays.size() - 1));

            elapse();
            assertEquals(1, reloads.get(), "only one reload per burst");

            service.scheduleReload("burst");
            elapse();
            assertEquals(2, reloads.get(), "a later edit reloads again");
        } finally {
            ConfigLoader.configReloadDebounceMillis = saved;
            service.shutdown();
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
        int saved = ConfigLoader.configReloadDebounceMillis;
        ConfigurationService service = new ConfigurationService();
        try {
            ConfigLoader.configReloadDebounceMillis = 20;
            CompletableFuture<Path> reloaded = new CompletableFuture<>();
            assertTrue(service.registerConfiguration("watched", file, reloaded::complete).isSuccess());

            Files.writeString(file, "a = 2\n");
            assertEquals(file, reloaded.get(20, TimeUnit.SECONDS));
        } finally {
            ConfigLoader.configReloadDebounceMillis = saved;
            service.shutdown();
        }
    }
}
