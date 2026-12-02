package com.quackers29.businesscraft.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Declarative descriptor for a single BusinessCraft network packet.
 * Both Forge and Fabric adapters consume these descriptors from {@link CommonPackets#ALL}.
 */
public record PacketDescriptor<T extends BCPacket>(
        ResourceLocation id,
        Direction direction,
        Class<T> type,
        BiConsumer<T, FriendlyByteBuf> encoder,
        Function<FriendlyByteBuf, T> decoder,
        BiConsumer<T, PacketContext> handler
) {
    public enum Direction {
        C2S,
        S2C
    }

    public PacketDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(encoder, "encoder");
        Objects.requireNonNull(decoder, "decoder");
        Objects.requireNonNull(handler, "handler");
    }
}
