package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.util.LoadedBlockEntities;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Server code that runs on its own must never load a chunk to reach a block entity. */
class UnloadedChunkLookupTest {
    private static final BlockPos POS = new BlockPos(1000, 64, 1000);

    @Test
    void lookup_isNotAttemptedForAnUnloadedPosition() {
        assertNull(LoadedBlockEntities.get(POS, pos -> false, pos -> fail("would load the chunk"), String.class));
        assertNull(LoadedBlockEntities.get(null, pos -> true, pos -> fail("no position"), String.class));
    }

    @Test
    void lookup_returnsOnlyTheRequestedTypeWhenLoaded() {
        assertEquals("be", LoadedBlockEntities.get(POS, pos -> true, pos -> "be", String.class));
        assertNull(LoadedBlockEntities.get(POS, pos -> true, pos -> 5, String.class));
    }
}
