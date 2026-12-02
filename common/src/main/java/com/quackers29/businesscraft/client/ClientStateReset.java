package com.quackers29.businesscraft.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of client-side static caches.
 * <p>
 * Session/server-wide caches (market prices, town map, contract lists, pending visit history)
 * register with {@link #register} and are cleared only by {@link #clearAll()} on disconnect.
 * The server may not resend those after a dimension change, so a level unload must not drop them.
 * <p>
 * Per-level render state (visualizations, town indicator radii) registers with
 * {@link #registerLevel} and is cleared by {@link #clearLevelState()} on world unload,
 * and also by {@link #clearAll()} on disconnect.
 */
public final class ClientStateReset {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClientStateReset.class);
    private static final Map<String, Runnable> SESSION_CACHES = new ConcurrentHashMap<>();
    private static final Map<String, Runnable> LEVEL_CACHES = new ConcurrentHashMap<>();

    private ClientStateReset() {
    }

    public static void register(String name, Runnable clear) {
        SESSION_CACHES.put(name, clear);
    }

    public static void registerLevel(String name, Runnable clear) {
        LEVEL_CACHES.put(name, clear);
    }

    public static void clearLevelState() {
        runAll(LEVEL_CACHES);
    }

    public static void clearAll() {
        runAll(SESSION_CACHES);
        clearLevelState();
    }

    private static void runAll(Map<String, Runnable> caches) {
        caches.forEach((name, clear) -> {
            try {
                clear.run();
            } catch (RuntimeException e) {
                LOGGER.error("Failed to clear client cache {}", name, e);
            }
        });
    }
}
