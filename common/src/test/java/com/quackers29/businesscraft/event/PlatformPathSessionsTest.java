package com.quackers29.businesscraft.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PlatformPathSessionsTest {
    @org.junit.jupiter.api.BeforeAll
    static void boot() {
        com.quackers29.businesscraft.testutil.McBootstrap.init();
    }

    @AfterEach
    void tearDown() {
        PlatformPathSessions.clearAll();
    }

    @Test
    void twoPlayersHaveIndependentSessions() {
        UUID playerA = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID playerB = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID platformA = UUID.fromString("10000000-0000-0000-0000-000000000001");
        UUID platformB = UUID.fromString("20000000-0000-0000-0000-000000000002");
        BlockPos townA = new BlockPos(1, 2, 3);
        BlockPos townB = new BlockPos(9, 8, 7);

        PlatformPathSessions.begin(playerA, Level.OVERWORLD, townA, platformA);
        PlatformPathSessions.begin(playerB, Level.OVERWORLD, townB, platformB);

        PlatformPathSessions.Session sessionA = PlatformPathSessions.get(playerA);
        PlatformPathSessions.Session sessionB = PlatformPathSessions.get(playerB);

        assertNotNull(sessionA);
        assertNotNull(sessionB);
        assertEquals(townA, sessionA.townBlockPos);
        assertEquals(townB, sessionB.townBlockPos);
        assertEquals(platformA, sessionA.platformId);
        assertEquals(platformB, sessionB.platformId);

        sessionA.awaitingSecondClick = true;
        assertFalse(sessionB.awaitingSecondClick);

        PlatformPathSessions.clear(playerA);
        assertNull(PlatformPathSessions.get(playerA));
        assertNotNull(PlatformPathSessions.get(playerB));
    }

    @Test
    void aClickOnlyResolvesTheTownInTheSessionDimensionWithTheChunkLoaded() {
        UUID player = UUID.fromString("00000000-0000-0000-0000-000000000003");
        BlockPos town = new BlockPos(5, 64, 5);
        PlatformPathSessions.begin(player, Level.OVERWORLD, town, UUID.randomUUID());
        PlatformPathSessions.Session session = PlatformPathSessions.get(player);
        List<BlockPos> chunkChecks = new ArrayList<>();

        assertEquals(Level.OVERWORLD, session.dimension);
        assertFalse(session.canResolveTown(Level.NETHER, chunkChecks::add));
        assertTrue(chunkChecks.isEmpty(), "another dimension must not touch chunks");
        assertFalse(session.canResolveTown(Level.OVERWORLD, pos -> false));
        assertTrue(session.canResolveTown(Level.OVERWORLD, chunkChecks::add));
        assertEquals(List.of(town), chunkChecks);
    }
}
