package com.quackers29.businesscraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/** Picks the payload sent with a screen opening, identically on both loaders. */
public final class ScreenOpeningData {
    private ScreenOpeningData() {
    }

    /**
     * The provider's own payload when it writes one, otherwise the block position when given.
     *
     * @return null when there is nothing to send
     */
    @Nullable
    public static Consumer<FriendlyByteBuf> select(Object menuProvider, @Nullable Object blockPos) {
        if (menuProvider instanceof OpeningDataWriter writer) {
            return writer::writeOpeningData;
        }
        if (blockPos instanceof BlockPos pos) {
            return buf -> buf.writeBlockPos(pos);
        }
        return null;
    }
}
