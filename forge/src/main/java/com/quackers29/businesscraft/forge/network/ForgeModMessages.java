package com.quackers29.businesscraft.forge.network;

import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.CommonPackets;
import com.quackers29.businesscraft.network.NetworkVersion;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.PacketDescriptor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.fml.ModList;

/**
 * Forge adapter that registers every packet from {@link CommonPackets#ALL}
 * on a single {@link SimpleChannel} and dispatches typed {@link PacketContext}s.
 */
public final class ForgeModMessages {
    /**
     * Client and server must run the same BusinessCraft version (see {@link NetworkVersion}).
     * Forge refuses the connection at login when the channel versions differ.
     */
    private static final String PROTOCOL_VERSION = NetworkVersion.of(modVersion());
    private static final ResourceLocation CHANNEL_NAME = new ResourceLocation(CommonPackets.MOD_ID, "main");

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            CHANNEL_NAME,
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static int nextPacketId = 0;

    private ForgeModMessages() {
    }

    /** The installed BusinessCraft version, or null when the mod list is not available. */
    private static String modVersion() {
        ModList modList = ModList.get();
        if (modList == null) {
            return null;
        }
        return modList.getModContainerById(CommonPackets.MOD_ID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse(null);
    }

    public static void register() {
        for (PacketDescriptor<?> descriptor : CommonPackets.ALL) {
            registerPacket(descriptor);
        }
    }

    private static <T extends BCPacket> void registerPacket(PacketDescriptor<T> descriptor) {
        NetworkDirection forgeDirection = descriptor.direction() == PacketDescriptor.Direction.C2S
                ? NetworkDirection.PLAY_TO_SERVER
                : NetworkDirection.PLAY_TO_CLIENT;

        CHANNEL.messageBuilder(descriptor.type(), nextPacketId++, forgeDirection)
                .encoder(descriptor.encoder())
                .decoder(descriptor.decoder())
                .consumerMainThread((msg, ctxSupplier) -> {
                    NetworkEvent.Context forgeCtx = ctxSupplier.get();
                    PacketContext context = new ForgePacketContext(forgeCtx, descriptor.direction());
                    descriptor.handler().accept(msg, context);
                    forgeCtx.setPacketHandled(true);
                })
                .add();
    }

    public static void sendToServer(Object message) {
        CHANNEL.sendToServer(message);
    }

    public static void sendToPlayer(Object message, ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    public static void sendToAllPlayers(Object message) {
        CHANNEL.send(PacketDistributor.ALL.noArg(), message);
    }

    public static void sendToAllTrackingChunk(Object message, Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        // Never load a chunk just to send: an unloaded chunk has nobody tracking it
        LevelChunk chunk = serverLevel.getChunkSource()
                .getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        if (chunk != null) {
            CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> chunk), message);
        }
    }

    private record ForgePacketContext(
            NetworkEvent.Context delegate,
            PacketDescriptor.Direction direction
    ) implements PacketContext {
        @Override
        public ServerPlayer sender() {
            return direction == PacketDescriptor.Direction.C2S ? delegate.getSender() : null;
        }

        @Override
        public void enqueueWork(Runnable work) {
            delegate.enqueueWork(work);
        }
    }
}
