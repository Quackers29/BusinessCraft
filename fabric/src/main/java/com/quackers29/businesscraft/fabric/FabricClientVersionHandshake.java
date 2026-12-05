package com.quackers29.businesscraft.fabric;

import com.quackers29.businesscraft.network.NetworkVersion;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;

import java.util.concurrent.CompletableFuture;

/**
 * Client half of {@link FabricVersionHandshake}: answers the server's version query with this
 * client's BusinessCraft version. The server decides whether the versions match. Kept apart so a
 * dedicated server never loads client networking classes.
 */
public final class FabricClientVersionHandshake {
    private static boolean registered = false;

    private FabricClientVersionHandshake() {
    }

    /** Called from {@link FabricClientSetup#onInitializeClient()}. */
    public static void register() {
        if (registered) {
            return;
        }
        String clientVersion = FabricVersionHandshake.localVersion();
        ClientLoginNetworking.registerGlobalReceiver(FabricVersionHandshake.CHANNEL,
                (client, handler, buf, listenerAdder) -> {
                    FriendlyByteBuf reply = PacketByteBufs.create();
                    reply.writeUtf(clientVersion, NetworkVersion.MAX_LENGTH);
                    return CompletableFuture.completedFuture(reply);
                });
        registered = true;
    }
}
