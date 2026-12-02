package com.quackers29.businesscraft.ui.managers;

import com.quackers29.businesscraft.client.ClientStateReset;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VisitorHistoryManagerResetTest {

    @Test
    void clearAllForgetsPendingVisitorHistoryOpen() {
        VisitorHistoryManager.rememberPendingOpen(null, BlockPos.ZERO, "history", null);
        assertTrue(VisitorHistoryManager.hasPendingOpen());

        ClientStateReset.clearAll();

        assertFalse(VisitorHistoryManager.hasPendingOpen());
    }

    @Test
    void clearLevelStateLeavesPendingVisitorHistoryOpen() {
        VisitorHistoryManager.rememberPendingOpen(null, BlockPos.ZERO, "history", null);
        assertTrue(VisitorHistoryManager.hasPendingOpen());

        ClientStateReset.clearLevelState();

        assertTrue(VisitorHistoryManager.hasPendingOpen());
        ClientStateReset.clearAll();
        assertFalse(VisitorHistoryManager.hasPendingOpen());
    }
}
