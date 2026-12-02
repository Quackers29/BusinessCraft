package com.quackers29.businesscraft.contract;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Anchors {@link ContractBoard} and {@link com.quackers29.businesscraft.data.ContractSavedData}
 * to the server's overworld across all loaders and dimensions so only one contract board
 * exists per world and it ticks once per server tick.
 */
public final class ContractBoardAnchor {
    private ContractBoardAnchor() {
    }

    /**
     * Resolves the canonical level that owns contract storage and board state.
     * Always returns {@code server.overworld()} when available, falling back to {@code level}
     * only if no server/overworld is attached (e.g. headless unit tests).
     */
    @Nullable
    public static ServerLevel resolveAnchorLevel(@Nullable ServerLevel level) {
        if (level == null) {
            return null;
        }
        MinecraftServer server = level.getServer();
        ServerLevel overworld = server != null ? server.overworld() : null;
        return resolveAnchor(level, overworld);
    }

    /**
     * Returns {@code true} if {@code level} is the canonical overworld anchor that should tick
     * the {@link ContractBoard} for the current server tick.
     */
    public static boolean isAnchorLevel(@Nullable ServerLevel level) {
        if (level == null) {
            return false;
        }
        MinecraftServer server = level.getServer();
        if (server != null && server.overworld() != null) {
            return isAnchor(level, server.overworld());
        }
        return level.dimension() == Level.OVERWORLD;
    }

    /**
     * Pure anchor resolution helper (unit-testable without a live {@link MinecraftServer}).
     */
    @Nullable
    public static <T> T resolveAnchor(@Nullable T level, @Nullable T overworld) {
        if (level == null) {
            return null;
        }
        return overworld != null ? overworld : level;
    }

    /**
     * Pure anchor check helper (unit-testable without a live {@link MinecraftServer}).
     */
    public static <T> boolean isAnchor(@Nullable T level, @Nullable T overworld) {
        return level != null && overworld != null && level == overworld;
    }
}
