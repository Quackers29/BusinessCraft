package com.quackers29.businesscraft.network;

import net.minecraft.server.level.ServerPlayer;

/**
 * Loader-neutral context passed to packet handlers.
 * Implemented by Forge and Fabric networking adapters so common packet
 * handlers never touch untyped {@code Object} contexts.
 */
public interface PacketContext {

    /**
     * Returns the sending player for {@link PacketDescriptor.Direction#C2S} packets,
     * or {@code null} for {@link PacketDescriptor.Direction#S2C} packets.
     */
    ServerPlayer sender();

    /**
     * Direction of the packet currently being handled.
     */
    PacketDescriptor.Direction direction();

    /**
     * Schedules {@code work} on the appropriate main thread
     * (server thread for C2S, client thread for S2C).
     */
    void enqueueWork(Runnable work);
}
