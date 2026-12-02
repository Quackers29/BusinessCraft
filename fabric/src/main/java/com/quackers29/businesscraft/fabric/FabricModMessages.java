package com.quackers29.businesscraft.fabric;

import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.CommonPackets;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.PacketDescriptor;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.BiConsumer;

/**
 * Fabric adapter that registers every packet from {@link CommonPackets#ALL}
 * using Fabric's networking API and dispatches typed {@link PacketContext}s.
 */
public final class FabricModMessages {
    private static final Logger LOGGER = LoggerFactory.getLogger(FabricModMessages.class);

    private static volatile MinecraftServer serverInstance;
    private static volatile BiConsumer<ResourceLocation, FriendlyByteBuf> clientSender;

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

    private static <T extends BCPacket> void registerServerPacket(PacketDescriptor<T> descriptor) {
        ServerPlayNetworking.registerGlobalReceiver(descriptor.id(), (server, player, handler, buf, responseSender) -> {
            try {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "[C2S RECEIVED] {} from {}", descriptor.id(), player.getName().getString());
                T packet = descriptor.decoder().apply(buf);
                PacketContext context = new FabricPacketContext(player, PacketDescriptor.Direction.C2S);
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

    /** Installed by {@link FabricClientModMessages}; stays null on a dedicated server. */
    static void setClientSender(BiConsumer<ResourceLocation, FriendlyByteBuf> sender) {
        clientSender = sender;
    }

    public static void sendToServer(Object message) {
        try {
            BiConsumer<ResourceLocation, FriendlyByteBuf> sender = clientSender;
            if (sender == null) {
                LOGGER.warn("sendToServer called without a client: {}",
                        message != null ? message.getClass().getName() : "null");
                return;
            }
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            PacketDescriptor<?> descriptor = encodePacket(message, buf);
            sender.accept(descriptor.id(), buf);
        } catch (Exception e) {
            LOGGER.error("Error in sendToServer for {}", message != null ? message.getClass().getName() : "null", e);
        }
    }

    /** Handlers already run on the main thread, so enqueued work runs there and then. */
    record FabricPacketContext(
            ServerPlayer sender,
            PacketDescriptor.Direction direction
    ) implements PacketContext {
        @Override
        public void enqueueWork(Runnable work) {
            work.run();
        }
    }
}
