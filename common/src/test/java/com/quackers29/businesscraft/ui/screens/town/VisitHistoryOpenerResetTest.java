package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.client.ClientStateReset;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VisitHistoryOpenerResetTest {

    @Test
    void clearAllForgetsPendingVisitorHistoryOpen() {
        VisitHistoryOpener.rememberPendingOpen(null, BlockPos.ZERO);
        assertTrue(VisitHistoryOpener.hasPendingOpen());

        ClientStateReset.clearAll();

        assertFalse(VisitHistoryOpener.hasPendingOpen());
    }

    @Test
    void clearLevelStateLeavesPendingVisitorHistoryOpen() {
        VisitHistoryOpener.rememberPendingOpen(null, BlockPos.ZERO);
        assertTrue(VisitHistoryOpener.hasPendingOpen());

        ClientStateReset.clearLevelState();

        assertTrue(VisitHistoryOpener.hasPendingOpen());
        ClientStateReset.clearAll();
        assertFalse(VisitHistoryOpener.hasPendingOpen());
    }
}
