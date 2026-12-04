package com.quackers29.businesscraft.fabric;

import com.quackers29.businesscraft.network.CommonPackets;
import com.quackers29.businesscraft.network.NetworkVersion;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Login-phase version check for Fabric, which has no channel version check like Forge's.
 * The server sends its BusinessCraft version as a login query; the client answers with its
 * own (see {@link FabricClientVersionHandshake}). A client on another version, or without
 * BusinessCraft, is disconnected with a clear message before it joins.
 */
public final class FabricVersionHandshake {
    private static final Logger LOGGER = LoggerFactory.getLogger(FabricVersionHandshake.class);

    static final ResourceLocation CHANNEL = new ResourceLocation(CommonPackets.MOD_ID, "version");

    private FabricVersionHandshake() {
    }

    /** This side's BusinessCraft network version. */
    static String localVersion() {
        return NetworkVersion.of(FabricLoader.getInstance()
                .getModContainer(CommonPackets.MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse(null));
    }

    /** Registers the server side of the handshake. Called from {@link BusinessCraftFabric}. */
    public static void registerServer() {
        String serverVersion = localVersion();

        ServerLoginConnectionEvents.QUERY_START.register((handler, server, sender, synchronizer) -> {
            FriendlyByteBuf buf = PacketByteBufs.create();
            buf.writeUtf(serverVersion, NetworkVersion.MAX_LENGTH);
            sender.sendPacket(CHANNEL, buf);
        });

        ServerLoginNetworking.registerGlobalReceiver(CHANNEL,
                (server, handler, understood, buf, synchronizer, responseSender) -> {
                    if (!understood) {
                        handler.disconnect(Component.literal(NetworkVersion.missingMessage(serverVersion)));
                        return;
                    }
                    String clientVersion;
                    try {
                        clientVersion = buf.readUtf(NetworkVersion.MAX_LENGTH);
                    } catch (RuntimeException e) {
                        LOGGER.warn("Malformed BusinessCraft version reply during login", e);
                        clientVersion = null;
                    }
                    if (!NetworkVersion.compatible(serverVersion, clientVersion)) {
                        LOGGER.info("Refused login: BusinessCraft {} on client, {} on server",
                                NetworkVersion.of(clientVersion), serverVersion);
                        handler.disconnect(Component.literal(
                                NetworkVersion.mismatchMessage(serverVersion, clientVersion)));
                    }
                });

        LOGGER.info("BusinessCraft version handshake registered ({})", serverVersion);
    }
}
