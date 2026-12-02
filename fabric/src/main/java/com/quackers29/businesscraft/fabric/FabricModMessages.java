package com.quackers29.businesscraft.fabric;

import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.CommonPackets;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.PacketDescriptor;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executor;

/**
 * Fabric adapter that registers every packet from {@link CommonPackets#ALL}
 * using Fabric's networking API and dispatches typed {@link PacketContext}s.
 */
public final class FabricModMessages {
    private static final Logger LOGGER = LoggerFactory.getLogger(FabricModMessages.class);

    private static volatile MinecraftServer serverInstance;
    private static volatile boolean clientPacketsRegistered = false;

    private FabricModMessages() {
    }

    /**
     * Registers all C2S server receivers from {@link CommonPackets#ALL}.
     */
    public static void register() {
        int c2sCount = 0;
        for (PacketDescriptor<?> descriptor : CommonPackets.ALL) {
            if (descriptor.direction() == PacketDescriptor.Direction.C2S) {
                registerServerPacket(descriptor);
                c2sCount++;
            }
        }
        LOGGER.info("Fabric server network receivers registered ({} C2S packets out of {} total)",
                c2sCount, CommonPackets.ALL.size());
    }

    /**
     * Registers all S2C client receivers from {@link CommonPackets#ALL}.
     * Called from {@link FabricClientSetup#onInitializeClient()}.
     */
    public static void registerClientPackets() {
        if (clientPacketsRegistered) {
            return;
        }
        int s2cCount = 0;
        for (PacketDescriptor<?> descriptor : CommonPackets.ALL) {
            if (descriptor.direction() == PacketDescriptor.Direction.S2C) {
                registerClientPacket(descriptor);
                s2cCount++;
            }
        }
        clientPacketsRegistered = true;
        LOGGER.info("Fabric client network receivers registered ({} S2C packets)", s2cCount);
    }

    private static <T extends BCPacket> void registerServerPacket(PacketDescriptor<T> descriptor) {
        ServerPlayNetworking.registerGlobalReceiver(descriptor.id(), (server, player, handler, buf, responseSender) -> {
            try {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "[C2S RECEIVED] {} from {}", descriptor.id(), player.getName().getString());
                T packet = descriptor.decoder().apply(buf);
                PacketContext context = new FabricPacketContext(player, PacketDescriptor.Direction.C2S, server::execute);
                server.execute(() -> {
                    try {
                        descriptor.handler().accept(packet, context);
                    } catch (Exception e) {
                        LOGGER.error("Error handling C2S packet {}", descriptor.id(), e);
                    }
                });
            } catch (Exception e) {
                LOGGER.debug("Rejected malformed C2S packet {} from {}: {}",
                        descriptor.id(), player.getName().getString(), e.getMessage());
            }
        });
    }

    private static <T extends BCPacket> void registerClientPacket(PacketDescriptor<T> descriptor) {
        ClientPlayNetworking.registerGlobalReceiver(descriptor.id(), (client, handler, buf, responseSender) -> {
            try {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "[S2C RECEIVED] {}", descriptor.id());
                T packet = descriptor.decoder().apply(buf);
                PacketContext context = new FabricPacketContext(null, PacketDescriptor.Direction.S2C, client::execute);
                client.execute(() -> {
                    try {
                        descriptor.handler().accept(packet, context);
                    } catch (Exception e) {
                        LOGGER.error("Error handling S2C packet {}", descriptor.id(), e);
                    }
                });
            } catch (Exception e) {
                LOGGER.error("Error decoding S2C packet {}", descriptor.id(), e);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static <T extends BCPacket> PacketDescriptor<T> encodePacket(Object message, FriendlyByteBuf buf) {
        if (!(message instanceof BCPacket bcPacket)) {
            throw new IllegalArgumentException("Packet must implement BCPacket: "
                    + (message == null ? "null" : message.getClass().getName()));
        }
        PacketDescriptor<T> descriptor = (PacketDescriptor<T>) CommonPackets.descriptorFor(bcPacket);
        descriptor.encoder().accept((T) bcPacket, buf);
        return descriptor;
    }

    public static void sendToPlayer(Object message, Object player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        try {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            PacketDescriptor<?> descriptor = encodePacket(message, buf);
            ServerPlayNetworking.send(serverPlayer, descriptor.id(), buf);
        } catch (Exception e) {
            LOGGER.error("Error in sendToPlayer for {}", message != null ? message.getClass().getName() : "null", e);
        }
    }

    public static void setServer(MinecraftServer server) {
        serverInstance = server;
    }

    public static void sendToAllPlayers(Object message) {
        try {
            MinecraftServer server = serverInstance;
            if (server != null) {
                for (ServerPlayer player : PlayerLookup.all(server)) {
                    sendToPlayer(message, player);
                }
            } else {
                LOGGER.warn("sendToAllPlayers called but server instance is null");
            }
        } catch (Exception e) {
            LOGGER.error("Error in sendToAllPlayers", e);
        }
    }

    public static void sendToAllTrackingChunk(Object message, Object level, Object pos) {
        try {
            if (!(level instanceof ServerLevel serverLevel)) {
                return;
            }
            if (pos instanceof BlockPos blockPos) {
                for (ServerPlayer player : PlayerLookup.tracking(serverLevel, blockPos)) {
                    sendToPlayer(message, player);
                }
            } else if (pos instanceof ChunkPos chunkPos) {
                for (ServerPlayer player : PlayerLookup.tracking(serverLevel, chunkPos)) {
                    sendToPlayer(message, player);
                }
            }
        } catch (Exception e) {
            LOGGER.error("Error in sendToAllTrackingChunk", e);
        }
    }

    public static void sendToServer(Object message) {
        try {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            PacketDescriptor<?> descriptor = encodePacket(message, buf);
            ClientPlayNetworking.send(descriptor.id(), buf);
        } catch (Exception e) {
            LOGGER.error("Error in sendToServer for {}", message != null ? message.getClass().getName() : "null", e);
        }
    }

    private record FabricPacketContext(
            ServerPlayer sender,
            PacketDescriptor.Direction direction,
            Executor mainThreadExecutor
    ) implements PacketContext {
        @Override
        public void enqueueWork(Runnable work) {
            mainThreadExecutor.execute(work);
        }
    }
}
