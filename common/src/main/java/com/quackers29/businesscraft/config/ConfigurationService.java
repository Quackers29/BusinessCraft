package com.quackers29.businesscraft.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public class ConfigurationService {
    /** Quiet time after the last file event before a changed config is reloaded. */
    static final int RELOAD_DEBOUNCE_MILLIS = 250;

    private static final Logger LOGGER = LoggerFactory.getLogger(ConfigurationService.class);
    
    private static ConfigurationService instance;
    
    private final Map<String, ConfigEntry> configurations = new ConcurrentHashMap<>();
    private final Map<String, WatchKey> watchKeys = new ConcurrentHashMap<>();
    /** Runs the delayed reloads. The blocking watch loop has its own thread so it cannot starve them. */
    private final ScheduledExecutorService executorService = Executors.newSingleThreadScheduledExecutor(
        r -> {
            Thread t = new Thread(r, "ConfigurationService-Reload");
            t.setDaemon(true);
            return t;
        }
    );
    
    private WatchService watchService;
    private volatile boolean isRunning = false;
    
    /** Runs {@code task} after {@code delayMillis}. */
    interface Scheduler {
        Future<?> schedule(Runnable task, long delayMillis);
    }

    private final Scheduler scheduler;

    ConfigurationService() {
        this(null);
    }

    /** @param scheduler replaces the real delay, or null for the service's own thread */
    ConfigurationService(Scheduler scheduler) {
        this.scheduler = scheduler != null ? scheduler
                : (task, delay) -> executorService.schedule(task, delay, TimeUnit.MILLISECONDS);
        try {
            this.watchService = FileSystems.getDefault().newWatchService();
            startWatching();
        } catch (IOException e) {
            LOGGER.error("Failed to initialize file watching service", e);
        }
    }
    
    /** Shuts down the shared service, if one was started. A later {@link #getInstance()} starts a fresh one. */
    public static synchronized void shutdownInstance() {
        if (instance != null) {
            instance.shutdown();
            instance = null;
        }
    }

    public static synchronized ConfigurationService getInstance() {
        if (instance == null) {
            instance = new ConfigurationService();
        }
        return instance;
    }
    
    /**
     * Watches {@code filePath} and runs {@code reloadCallback} after it changes.
     *
     * @return why the file could not be registered, or empty on success
     */
    public Optional<String> registerConfiguration(String configName, Path filePath, Consumer<Path> reloadCallback) {
        if (configName != null && !configName.trim().isEmpty() && filePath != null && !Files.exists(filePath)) {
            return Optional.of("Configuration file does not exist: " + filePath);
        }
        return registerFiles(configName, filePath == null ? null : List.of(filePath), reloadCallback);
    }

    /**
     * Watches several files as one configuration: changes to any of them share one debounce and
     * one reload. A file may be missing for now, but its folder must exist.
     *
     * @param reloadCallback receives the file that changed last
     * @return why the files could not be registered, or empty on success
     */
    public Optional<String> registerFiles(String configName, List<Path> filePaths,
            Consumer<Path> reloadCallback) {
        if (configName == null || configName.trim().isEmpty()) {
            return Optional.of("Configuration name cannot be null or empty");
        }
        
        if (filePaths == null || filePaths.isEmpty()) {
            return Optional.of("File path cannot be null");
        }
        
        if (reloadCallback == null) {
            return Optional.of("Reload callback cannot be null");
        }
        
        try {
            for (Path filePath : filePaths) {
                Path parentDir = filePath.getParent();
                if (parentDir == null) {
                    return Optional.of("Cannot determine parent directory for: " + filePath);
                }
                if (!Files.isDirectory(parentDir)) {
                    return Optional.of("Configuration folder does not exist: " + parentDir);
                }
                String dirKey = parentDir.toString();
                if (!watchKeys.containsKey(dirKey)) {
                    WatchKey watchKey = parentDir.register(watchService, 
                        StandardWatchEventKinds.ENTRY_MODIFY,
                        StandardWatchEventKinds.ENTRY_CREATE,
                        StandardWatchEventKinds.ENTRY_DELETE);
                    watchKeys.put(dirKey, watchKey);
                    LOGGER.info("Registered file watcher for directory: {}", parentDir);
                }
            }
            
            configurations.put(configName, new ConfigEntry(filePaths, reloadCallback));
            
            LOGGER.info("Registered configuration '{}' for hot-reloading: {}", configName, filePaths);
            return Optional.empty();
            
        } catch (IOException e) {
            return Optional.of("Failed to register file watcher: " + e.getMessage());
        } catch (Exception e) {
            return Optional.of("Failed to register configuration: " + e.getMessage());
        }
    }
    
    /** @return false if no configuration is registered under {@code configName} */
    public boolean unregisterConfiguration(String configName) {
        if (configName == null || configurations.remove(configName) == null) {
            return false;
        }
        
        LOGGER.info("Unregistered configuration: {}", configName);
        return true;
    }
    
    private void startWatching() {
        if (isRunning) {
            return;
        }
        
        isRunning = true;
        Thread watcher = new Thread(this::watchForChanges, "ConfigurationService-Watcher");
        watcher.setDaemon(true);
        watcher.start();
        LOGGER.info("Started configuration file watching service");
    }
    
    private void watchForChanges() {
        while (isRunning) {
            try {
                WatchKey key = watchService.take();
                
                for (WatchEvent<?> event : key.pollEvents()) {
                    WatchEvent.Kind<?> kind = event.kind();
                    
                    if (kind == StandardWatchEventKinds.OVERFLOW) {
                        LOGGER.warn("File watch event overflow detected");
                        continue;
                    }
                    
                    @SuppressWarnings("unchecked")
                    WatchEvent<Path> pathEvent = (WatchEvent<Path>) event;
                    Path filename = pathEvent.context();
                    
                    handleFileChange(key, filename, kind);
                }
                
                boolean valid = key.reset();
                if (!valid) {
                    LOGGER.warn("Watch key is no longer valid, removing from registry");
                    watchKeys.values().removeIf(k -> k.equals(key));
                }
                
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (ClosedWatchServiceException e) {
                break;
            } catch (Exception e) {
                LOGGER.error("Error in file watching loop", e);
            }
        }
        
        LOGGER.info("File watching service stopped");
    }
    
    private void handleFileChange(WatchKey key, Path filename, WatchEvent.Kind<?> kind) {
        String changedDir = null;
        for (Map.Entry<String, WatchKey> entry : watchKeys.entrySet()) {
            if (entry.getValue().equals(key)) {
                changedDir = entry.getKey();
                break;
            }
        }
        
        if (changedDir == null) {
            return;
        }
        
        fileChanged(Paths.get(changedDir, filename.toString()), kind);
    }

    /** Schedules the reload of whichever configuration watches {@code fullPath}, if any. */
    void fileChanged(Path fullPath, WatchEvent.Kind<?> kind) {
        for (Map.Entry<String, ConfigEntry> entry : configurations.entrySet()) {
            ConfigEntry config = entry.getValue();
            
            if (config.filePaths.contains(fullPath)) {
                LOGGER.debug("Configuration file changed: {} ({})", fullPath, kind);
                config.lastChanged = fullPath;
                scheduleReload(entry.getKey());
                break;
            }
        }
    }

    /**
     * Debounced reload: every change restarts the quiet period, so a burst of writes reloads
     * once, after the last of them.
     */
    synchronized void scheduleReload(String configName) {
        ConfigEntry config = configurations.get(configName);
        if (config == null || executorService.isShutdown()) {
            return;
        }
        if (config.pending != null) {
            config.pending.cancel(false);
        }
        config.pending = scheduler.schedule(() -> {
            try {
                config.reloadCallback.accept(config.lastChanged);
                LOGGER.info("Successfully reloaded configuration: {}", configName);
            } catch (Exception e) {
                LOGGER.error("Failed to reload configuration '{}': {}", configName, e.getMessage(), e);
            }
        }, RELOAD_DEBOUNCE_MILLIS);
    }
    
    public int getRegisteredConfigurationCount() {
        return configurations.size();
    }
    
    public boolean isConfigurationRegistered(String configName) {
        return configurations.containsKey(configName);
    }
    
    public void shutdown() {
        LOGGER.info("Shutting down configuration service...");
        
        isRunning = false;
        
        try {
            executorService.shutdown();
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
            Thread.currentThread().interrupt();
        }
        
        try {
            if (watchService != null) {
                watchService.close();
            }
        } catch (IOException e) {
            LOGGER.error("Error closing watch service", e);
        }
        
        configurations.clear();
        watchKeys.clear();
        
        LOGGER.info("Configuration service shutdown complete");
    }
    
    private static class ConfigEntry {
        final List<Path> filePaths;
        final Consumer<Path> reloadCallback;
        volatile Path lastChanged;
        /** Reload waiting out the debounce period. Guarded by the service monitor. */
        Future<?> pending;
        
        ConfigEntry(List<Path> filePaths, Consumer<Path> reloadCallback) {
            this.filePaths = List.copyOf(filePaths);
            this.lastChanged = this.filePaths.get(0);
            this.reloadCallback = reloadCallback;
        }
    }
}
