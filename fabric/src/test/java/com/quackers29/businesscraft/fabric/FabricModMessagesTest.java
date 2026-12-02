package com.quackers29.businesscraft.fabric;

import com.quackers29.businesscraft.network.CommonPackets;
import com.quackers29.businesscraft.network.PacketDescriptor;
import com.quackers29.businesscraft.network.packets.town.ToggleTouristSpawningPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FabricModMessagesTest {

    @BeforeAll
    static void boot() {
        FabricTestBootstrap.init();
    }

    @AfterEach
    void clearSender() {
        FabricModMessages.setClientSender(null);
    }

    @Test
    void sendToServerEncodesUnderTheDescriptorId() {
        List<ResourceLocation> ids = new ArrayList<>();
        List<FriendlyByteBuf> buffers = new ArrayList<>();
        FabricModMessages.setClientSender((id, buf) -> {
            ids.add(id);
            buffers.add(buf);
        });
        ToggleTouristSpawningPacket packet = new ToggleTouristSpawningPacket(new BlockPos(4, 70, -9));

        FabricModMessages.sendToServer(packet);

        assertEquals(List.of(CommonPackets.byType(ToggleTouristSpawningPacket.class).id()), ids);
        assertEquals(new BlockPos(4, 70, -9), new ToggleTouristSpawningPacket(buffers.get(0)).getPos());
    }

    @Test
    void nonPacketsAndSendsWithoutAClientAreDroppedQuietly() {
        assertDoesNotThrow(() -> FabricModMessages.sendToServer(new ToggleTouristSpawningPacket(BlockPos.ZERO)));

        List<ResourceLocation> ids = new ArrayList<>();
        FabricModMessages.setClientSender((id, buf) -> ids.add(id));
        assertDoesNotThrow(() -> FabricModMessages.sendToServer("not a packet"));
        assertDoesNotThrow(() -> FabricModMessages.sendToPlayer("not a packet", "not a player"));
        assertDoesNotThrow(() -> FabricModMessages.sendToAllTrackingChunk("x", "not a level", "not a position"));
        assertTrue(ids.isEmpty());
    }

    @Test
    void enqueuedWorkRunsImmediatelyBecauseHandlersAreAlreadyOnTheMainThread() {
        List<String> ran = new ArrayList<>();
        FabricModMessages.FabricPacketContext context =
                new FabricModMessages.FabricPacketContext(null, PacketDescriptor.Direction.C2S);

        context.enqueueWork(() -> ran.add("done"));

        assertEquals(List.of("done"), ran);
    }
}
