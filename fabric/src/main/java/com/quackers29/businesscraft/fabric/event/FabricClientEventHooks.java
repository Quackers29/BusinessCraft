package com.quackers29.businesscraft.fabric.event;

import com.quackers29.businesscraft.api.DevShowcaseHooks;
import com.quackers29.businesscraft.api.EventCallbacks;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.packets.ui.OpenTownInterfacePacket;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

/**
 * Client-only Fabric event wiring. Kept out of {@link FabricEventCallbackHandler}
 * so a dedicated server never loads client classes.
 */
public final class FabricClientEventHooks {
    private FabricClientEventHooks() {
    }

    /**
     * Dispatches a keyboard event from {@code KeyboardHandlerMixin} to registered key callbacks.
     *
     * @return {@code true} if a callback consumed the event and vanilla handling should be cancelled
     */
    public static boolean dispatchKeyInput(int keyCode, int action) {
        for (EventCallbacks.KeyInputCallback callback : FabricEventCallbackHandler.keyInputCallbacks) {
            if (callback.onKeyInput(keyCode, action)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Dispatches a mouse scroll event from {@code MouseHandlerMixin} to registered scroll callbacks.
     *
     * @return {@code true} if a callback consumed the scroll and vanilla handling should be cancelled
     */
    public static boolean dispatchMouseScroll(double scrollDelta) {
        for (EventCallbacks.MouseScrollCallback callback : FabricEventCallbackHandler.mouseScrollCallbacks) {
            if (callback.onMouseScroll(scrollDelta)) {
                return true;
            }
        }
        return false;
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            DevShowcaseHooks.get().onClientTick();
            for (EventCallbacks.ClientTickCallback callback : FabricEventCallbackHandler.clientTickCallbacks) {
                callback.onClientTick();
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            com.quackers29.businesscraft.client.ClientStateReset.clearAll();
            if (client.level != null) {
                for (EventCallbacks.LevelUnloadCallback callback : FabricEventCallbackHandler.levelUnloadCallbacks) {
                    callback.onLevelUnload(client.level);
                }
            }
        });

        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (hand != InteractionHand.MAIN_HAND) {
                return InteractionResult.PASS;
            }
            BlockPos pos = hitResult.getBlockPos();
            if (world.getBlockState(pos).getBlock() instanceof com.quackers29.businesscraft.block.TownInterfaceBlock) {
                PlatformAccess.getNetworkMessages().sendToServer(new OpenTownInterfacePacket(pos));
            }
            return InteractionResult.PASS;
        });

        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
            for (EventCallbacks.RenderLevelCallback callback : FabricEventCallbackHandler.renderLevelCallbacks) {
                callback.onRenderLevel("AFTER_TRANSLUCENT_BLOCKS", context.tickDelta(), context);
            }
        });
    }
}
