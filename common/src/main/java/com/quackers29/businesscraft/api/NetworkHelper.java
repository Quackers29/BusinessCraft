package com.quackers29.businesscraft.api;

/**
 * Loader-neutral helper for server-initiated screen opening.
 */
public interface NetworkHelper {
    void openScreen(Object player, Object menuProvider);

    void openScreen(Object player, Object menuProvider, Object blockPos);
}
