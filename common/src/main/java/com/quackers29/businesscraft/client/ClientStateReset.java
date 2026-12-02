package com.quackers29.businesscraft.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of client-side static caches that describe the connected server or loaded world.
 * Each cache registers its own clear callback when its class loads; the loaders call
 * {@link #clearAll()} on disconnect and world unload.
 */
public final class ClientStateReset {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClientStateReset.class);
    private static final Map<String, Runnable> CACHES = new ConcurrentHashMap<>();

    private ClientStateReset() {
    }

    public static void register(String name, Runnable clear) {
        CACHES.put(name, clear);
    }

    public static void clearAll() {
        CACHES.forEach((name, clear) -> {
            try {
                clear.run();
            } catch (RuntimeException e) {
                LOGGER.error("Failed to clear client cache {}", name, e);
            }
        });
    }
}
