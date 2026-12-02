package com.quackers29.businesscraft.event;

import com.quackers29.businesscraft.api.EventCallbacks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: both loaders run right-click callbacks for the same clicks. */
class RightClickDispatchTest {

    @Test
    void onlyServerSideMainHandClicksReachCallbacks() {
        AtomicInteger calls = new AtomicInteger();
        List<EventCallbacks.RightClickBlockCallback> callbacks = List.of((p, l, pos) -> {
            calls.incrementAndGet();
            return true;
        });

        assertFalse(dispatch(callbacks, true, InteractionHand.MAIN_HAND));
        assertFalse(dispatch(callbacks, false, InteractionHand.OFF_HAND));
        assertEquals(0, calls.get());
        assertTrue(dispatch(callbacks, false, InteractionHand.MAIN_HAND));
        assertEquals(1, calls.get());
    }

    @Test
    void firstConsumingCallbackStopsTheRest() {
        AtomicInteger later = new AtomicInteger();
        List<EventCallbacks.RightClickBlockCallback> callbacks = List.of((p, l, pos) -> true, (p, l, pos) -> {
            later.incrementAndGet();
            return false;
        });

        assertTrue(dispatch(callbacks, false, InteractionHand.MAIN_HAND));
        assertEquals(0, later.get());
    }

    private static boolean dispatch(List<EventCallbacks.RightClickBlockCallback> callbacks, boolean clientSide,
            InteractionHand hand) {
        return RightClickDispatch.dispatch(callbacks, clientSide, hand, null, null, BlockPos.ZERO);
    }
}
