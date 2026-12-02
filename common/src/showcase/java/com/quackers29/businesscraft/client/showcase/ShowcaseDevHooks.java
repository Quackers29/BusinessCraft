package com.quackers29.businesscraft.client.showcase;

import com.quackers29.businesscraft.api.DevShowcaseHooks;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * {@link DevShowcaseHooks} implementation shipped only in the dev {@code showcase} sourceSet.
 *
 * <p>Loaded via {@code META-INF/services/com.quackers29.businesscraft.api.DevShowcaseHooks}.
 * Must not reference {@code net.minecraft.client.*} types in field types or method signatures
 * so dedicated-server startup never attempts to load client classes.
 */
public final class ShowcaseDevHooks implements DevShowcaseHooks {
    private static volatile boolean vanillaTouristScreen;
    private static volatile boolean suppressTouristHover;

    @Override
    public void onServerSetup() {
        MultiplayerSmokeServer.initialize();
    }

    @Override
    public void onServerLevelTick(ServerLevel level) {
        MultiplayerSmokeServer.onLevelTick(level);
    }

    @Override
    public void onClientTick() {
        Showcase.tick();
    }

    @Override
    public boolean isShowcaseActive() {
        return ShowcaseSelection.enabled(System.getProperty("businesscraft.showcase"));
    }

    @Override
    @Nullable
    public String nextTownNameOrNull() {
        return ShowcaseTownNames.isActive() ? ShowcaseTownNames.next() : null;
    }

    @Override
    public boolean useVanillaTouristScreen() {
        return vanillaTouristScreen;
    }

    @Override
    public boolean suppressTouristHover() {
        return suppressTouristHover;
    }

    @Override
    public void onTouristScreenClosed() {
        suppressTouristHover = false;
    }

    static void setVanillaTouristScreen(boolean enabled) {
        vanillaTouristScreen = enabled;
    }

    static void setSuppressTouristHover(boolean suppress) {
        suppressTouristHover = suppress;
    }
}
