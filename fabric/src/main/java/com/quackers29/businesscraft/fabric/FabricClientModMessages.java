package com.quackers29.businesscraft.fabric;

import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.CommonPackets;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.PacketDescriptor;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client half of {@link FabricModMessages}, kept apart so a dedicated server never loads
 * client networking classes.
 */
public final class FabricClientModMessages {
    private static final Logger LOGGER = LoggerFactory.getLogger(FabricClientModMessages.class);
    private static boolean registered = false;

    private FabricClientModMessages() {
    }

    /**
     * Registers all S2C client receivers from {@link CommonPackets#ALL} and the C2S sender.
     * Called from {@link FabricClientSetup#onInitializeClient()}.
     */
    public static void register() {
        if (registered) {
            return;
        }
        FabricModMessages.setClientSender(ClientPlayNetworking::send);
        int s2cCount = 0;
        for (PacketDescriptor<?> descriptor : CommonPackets.ALL) {
            if (descriptor.direction() == PacketDescriptor.Direction.S2C) {
                registerReceiver(descriptor);
                s2cCount++;
            }
        }
        registered = true;
        LOGGER.info("Fabric client network receivers registered ({} S2C packets)", s2cCount);
    }

    private static <T extends BCPacket> void registerReceiver(PacketDescriptor<T> descriptor) {
        ClientPlayNetworking.registerGlobalReceiver(descriptor.id(), (client, handler, buf, responseSender) -> {
            try {
                DebugConfig.debug(LOGGER, DebugConfig.NETWORK_PACKETS,
                        "[S2C RECEIVED] {}", descriptor.id());
                T packet = descriptor.decoder().apply(buf);
                PacketContext context = new FabricModMessages.FabricPacketContext(null, PacketDescriptor.Direction.S2C);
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
}
