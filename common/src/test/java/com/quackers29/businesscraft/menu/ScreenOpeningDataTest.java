package com.quackers29.businesscraft.menu;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: Forge ignored a provider's own opening payload when given a position. */
class ScreenOpeningDataTest {

    @Test
    void providerPayloadWinsOverThePosition() {
        OpeningDataWriter writer = buf -> buf.writeInt(42);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        ScreenOpeningData.select(writer, new BlockPos(1, 2, 3)).accept(buf);

        assertEquals(42, buf.readInt());
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void positionIsSentForPlainProviders_andNothingWithoutOne() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        ScreenOpeningData.select(new Object(), new BlockPos(1, 2, 3)).accept(buf);

        assertEquals(new BlockPos(1, 2, 3), buf.readBlockPos());
        assertNull(ScreenOpeningData.select(new Object(), null));
    }
}
