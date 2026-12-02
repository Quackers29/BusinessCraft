package com.quackers29.businesscraft.town.data;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The buffer packet names no town, so only viewers of that town's Payment Board may receive it. */
class BufferBroadcastScopeTest {

    @Test
    void onlyViewersOfThatTownsBoardReceiveTheUpdate() {
        BlockPos town = new BlockPos(0, 64, 0);
        Map<String, BlockPos> openBoards = Map.of(
                "here", new BlockPos(0, 64, 0),
                "elsewhere", new BlockPos(500, 64, 0));

        assertEquals(List.of("here"), ClientSyncHelper.boardViewers(
                List.of("here", "elsewhere", "noBoard"), openBoards::get, town));
    }
}
