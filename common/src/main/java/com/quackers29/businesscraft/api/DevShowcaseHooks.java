package com.quackers29.businesscraft.api;

import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

import java.util.ServiceLoader;

/**
 * Runtime SPI for development-only showcase and smoke harnesses.
 *
 * <p>Production JARs ship no implementation, so {@link #get()} resolves to {@link #NO_OP}
 * (pure no-op methods that the JIT inlines away). Dev runs ({@code runClient}/{@code runServer})
 * and tests include the {@code showcase} sourceSet, which registers an implementation via
 * {@code META-INF/services/com.quackers29.businesscraft.api.DevShowcaseHooks}.
 */
public interface DevShowcaseHooks {
    DevShowcaseHooks NO_OP = new DevShowcaseHooks() {
    };

    /** Called during mod common setup (both client and dedicated server). */
    default void onServerSetup() {
    }

    /** Called at the end of every server level tick. */
    default void onServerLevelTick(ServerLevel level) {
    }

    /** Called at the end of every client tick (client side only). */
    default void onClientTick() {
    }

    /** Returns true when a showcase run is active (used for layout diagnostics). */
    default boolean isShowcaseActive() {
        return false;
    }

    /** Returns a pinned town name when a showcase/smoke run is active, or {@code null} for normal naming. */
    @Nullable
    default String nextTownNameOrNull() {
        return null;
    }

    /** Returns true only while the showcase harness is photographing the vanilla merchant screen on a tourist. */
    default boolean useVanillaTouristScreen() {
        return false;
    }

    /** Returns true while the showcase harness suppresses cursor hover tooltips on {@code TouristScreen}. */
    default boolean suppressTouristHover() {
        return false;
    }

    /** Notifies the harness that {@code TouristScreen} closed so any hover suppression resets. */
    default void onTouristScreenClosed() {
    }

    static DevShowcaseHooks get() {
        return Holder.INSTANCE;
    }

    final class Holder {
        static final DevShowcaseHooks INSTANCE = load(DevShowcaseHooks.class.getClassLoader());

        private Holder() {
        }

        static DevShowcaseHooks load(ClassLoader classLoader) {
            ServiceLoader<DevShowcaseHooks> loader = ServiceLoader.load(DevShowcaseHooks.class, classLoader);
            for (DevShowcaseHooks hooks : loader) {
                return hooks;
            }
            return NO_OP;
        }
    }
}
