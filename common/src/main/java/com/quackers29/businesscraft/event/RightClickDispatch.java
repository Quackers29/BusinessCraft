package com.quackers29.businesscraft.event;

import com.quackers29.businesscraft.api.EventCallbacks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;

/** The rule both loaders use to run right-click block callbacks: server side, main hand only. */
public final class RightClickDispatch {
    private RightClickDispatch() {
    }

    /** @return true when a callback consumed the click and the loader should cancel it */
    public static boolean dispatch(List<EventCallbacks.RightClickBlockCallback> callbacks, boolean clientSide,
            InteractionHand hand, Player player, Level level, BlockPos pos) {
        if (clientSide || hand != InteractionHand.MAIN_HAND) {
            return false;
        }
        for (EventCallbacks.RightClickBlockCallback callback : callbacks) {
            if (callback.onRightClickBlock(player, level, pos)) {
                return true;
            }
        }
        return false;
    }
}
