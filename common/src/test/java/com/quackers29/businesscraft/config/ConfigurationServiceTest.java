package com.quackers29.businesscraft.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Regression: the watch loop occupied the only executor thread, so reloads never ran. */
class ConfigurationServiceTest {

    @TempDir
    Path dir;

    @Test
    void editingAWatchedFileRunsItsReload_everyTime() throws IOException, InterruptedException {
        Path file = Files.writeString(dir.resolve("watched.toml"), "a = 1\n");
        ConfigurationService service = new ConfigurationService();
        try {
            Semaphore reloads = new Semaphore(0);
            assertTrue(service.registerConfiguration("watched", file, path -> reloads.release()).isSuccess());

            Files.writeString(file, "a = 2\n");
            assertTrue(reloads.tryAcquire(20, TimeUnit.SECONDS), "first edit was never reloaded");

            // Past the service's repeat-event window, and after any events left from the first edit
            Thread.sleep(1500);
            reloads.drainPermits();
            Files.writeString(file, "a = 3\n");
            assertTrue(reloads.tryAcquire(20, TimeUnit.SECONDS), "second edit was never reloaded");
        } finally {
            service.shutdown();
        }
    }
}
