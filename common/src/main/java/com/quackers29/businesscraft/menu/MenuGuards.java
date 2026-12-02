package com.quackers29.businesscraft.menu;

import com.quackers29.businesscraft.network.ServerPacketGuards;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.function.BooleanSupplier;

/**
 * Shared {@code stillValid} rules for every BusinessCraft menu. Reach comes from
 * {@code network.maxInteractionReach} via {@link ServerPacketGuards}.
 */
public final class MenuGuards {

    private MenuGuards() {
    }

    /**
     * Pure rule. Checks run in order and stop at the first failure, so the target is
     * never looked up for a player in another dimension, out of reach, or when its
     * chunk is not loaded (looking it up would force-load the chunk).
     */
    public static boolean targetValid(boolean sameDimension, boolean withinReach,
            BooleanSupplier chunkLoaded, BooleanSupplier targetAlive) {
        return sameDimension && withinReach && chunkLoaded.getAsBoolean() && targetAlive.getAsBoolean();
    }

    /** A menu bound to a block entity of {@code type} at {@code pos} in {@code menuLevel}. */
    public static boolean blockMenuValid(Level menuLevel, Player player, BlockPos pos,
            Class<? extends BlockEntity> type) {
        if (menuLevel == null || player == null || pos == null) {
            return false;
        }
        return targetValid(player.level() == menuLevel,
                ServerPacketGuards.withinReach(player.getX(), player.getY(), player.getZ(), pos),
                () -> menuLevel.hasChunkAt(pos),
                () -> {
                    BlockEntity blockEntity = menuLevel.getBlockEntity(pos);
                    return type.isInstance(blockEntity) && !blockEntity.isRemoved();
                });
    }

    /** A menu bound to a live entity. */
    public static boolean entityMenuValid(Player player, Entity target) {
        if (player == null || target == null) {
            return false;
        }
        return targetValid(player.level() == target.level(),
                ServerPacketGuards.withinReachDistanceSqr(player.distanceToSqr(target)),
                () -> target.level().hasChunkAt(target.blockPosition()),
                () -> target.isAlive() && !target.isRemoved());
    }
}
