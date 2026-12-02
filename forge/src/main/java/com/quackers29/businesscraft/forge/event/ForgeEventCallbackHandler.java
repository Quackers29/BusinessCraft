package com.quackers29.businesscraft.forge.event;

import com.quackers29.businesscraft.api.DevShowcaseHooks;
import com.quackers29.businesscraft.api.EventCallbacks;
import com.quackers29.businesscraft.event.RightClickDispatch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Forge event handler wrapper that invokes platform-agnostic callbacks.
 * This class bridges Forge events to common module callbacks.
 */
@Mod.EventBusSubscriber(modid = "businesscraft", bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ForgeEventCallbackHandler {

    // Server-side callbacks
    private static final List<EventCallbacks.PlayerTickCallback> playerTickCallbacks = new ArrayList<>();
    private static final List<EventCallbacks.PlayerLoginCallback> playerLoginCallbacks = new ArrayList<>();
    private static final List<EventCallbacks.PlayerLogoutCallback> playerLogoutCallbacks = new ArrayList<>();
    private static final List<EventCallbacks.RightClickBlockCallback> rightClickBlockCallbacks = new ArrayList<>();

    // Client-side callbacks
    private static final List<EventCallbacks.ClientTickCallback> clientTickCallbacks = new ArrayList<>();
    private static final List<EventCallbacks.KeyInputCallback> keyInputCallbacks = new ArrayList<>();
    private static final List<EventCallbacks.MouseScrollCallback> mouseScrollCallbacks = new ArrayList<>();
    private static final List<EventCallbacks.RenderLevelCallback> renderLevelCallbacks = new ArrayList<>();
    private static final List<EventCallbacks.LevelUnloadCallback> levelUnloadCallbacks = new ArrayList<>();

    // Server-side event handlers
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.side.isClient() || event.phase != TickEvent.Phase.END) {
            return;
        }

        if (event.player instanceof ServerPlayer serverPlayer) {
            net.minecraft.server.level.ServerLevel serverLevel = serverPlayer.serverLevel();
            BlockPos position = serverPlayer.blockPosition();

            for (EventCallbacks.PlayerTickCallback callback : playerTickCallbacks) {
                callback.onPlayerTick(serverPlayer, serverLevel, position);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            net.minecraft.server.level.ServerLevel serverLevel = serverPlayer.serverLevel();
            BlockPos position = serverPlayer.blockPosition();

            for (EventCallbacks.PlayerLoginCallback callback : playerLoginCallbacks) {
                callback.onPlayerLogin(serverPlayer, serverLevel, position);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ServerPlayer serverPlayer = (ServerPlayer) player;

            for (EventCallbacks.PlayerLogoutCallback callback : playerLogoutCallbacks) {
                callback.onPlayerLogout(serverPlayer);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        // Same as Fabric: a respawned player is set up again like a fresh login
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            for (EventCallbacks.PlayerLoginCallback callback : playerLoginCallbacks) {
                callback.onPlayerLogin(serverPlayer, serverPlayer.serverLevel(), serverPlayer.blockPosition());
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (RightClickDispatch.dispatch(rightClickBlockCallbacks, event.getLevel().isClientSide(), event.getHand(),
                event.getEntity(), event.getLevel(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level) {
            for (EventCallbacks.LevelUnloadCallback callback : levelUnloadCallbacks) {
                callback.onLevelUnload(level);
            }
        }
    }

    // Client-side event handlers
    @Mod.EventBusSubscriber(modid = "businesscraft", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static class Client {
        @SubscribeEvent
        public static void onClientDisconnect(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
            com.quackers29.businesscraft.client.ClientStateReset.clearAll();
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                DevShowcaseHooks.get().onClientTick();
                for (EventCallbacks.ClientTickCallback callback : clientTickCallbacks) {
                    callback.onClientTick();
                }
            }
        }

        @SubscribeEvent
        public static void onKeyInput(InputEvent.Key event) {
            for (EventCallbacks.KeyInputCallback callback : keyInputCallbacks) {
                // InputEvent.Key is not cancelable; a handled key only stops the other callbacks
                if (callback.onKeyInput(event.getKey(), event.getAction())) {
                    break;
                }
            }
        }

        @SubscribeEvent
        public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
            for (EventCallbacks.MouseScrollCallback callback : mouseScrollCallbacks) {
                if (callback.onMouseScroll(event.getScrollDelta())) {
                    event.setCanceled(true);
                    break;
                }
            }
        }

        @SubscribeEvent
        public static void onRenderLevelStage(RenderLevelStageEvent event) {
            // Normalize stage name: remove "minecraft:" prefix and convert to uppercase
            String stageStr = event.getStage().toString();
            if (stageStr.startsWith("minecraft:")) {
                stageStr = stageStr.substring("minecraft:".length());
            }
            String stageName = stageStr.toUpperCase();
            float partialTick = event.getPartialTick();

            // Invoke all registered callbacks for this stage
            for (EventCallbacks.RenderLevelCallback callback : renderLevelCallbacks) {
                callback.onRenderLevel(stageName, partialTick, event);
            }
        }
    }

    // Registration methods (called by ForgeEventHelper)
    public static void registerPlayerTickCallback(EventCallbacks.PlayerTickCallback callback) {
        playerTickCallbacks.add(callback);
    }

    public static void registerPlayerLoginCallback(EventCallbacks.PlayerLoginCallback callback) {
        playerLoginCallbacks.add(callback);
    }

    public static void registerPlayerLogoutCallback(EventCallbacks.PlayerLogoutCallback callback) {
        playerLogoutCallbacks.add(callback);
    }

    public static void registerRightClickBlockCallback(EventCallbacks.RightClickBlockCallback callback) {
        rightClickBlockCallbacks.add(callback);
    }

    public static void registerClientTickCallback(EventCallbacks.ClientTickCallback callback) {
        clientTickCallbacks.add(callback);
    }

    public static void registerKeyInputCallback(EventCallbacks.KeyInputCallback callback) {
        keyInputCallbacks.add(callback);
    }

    public static void registerMouseScrollCallback(EventCallbacks.MouseScrollCallback callback) {
        mouseScrollCallbacks.add(callback);
    }

    public static void registerRenderLevelCallback(EventCallbacks.RenderLevelCallback callback) {
        renderLevelCallbacks.add(callback);
    }

    public static void registerLevelUnloadCallback(EventCallbacks.LevelUnloadCallback callback) {
        levelUnloadCallbacks.add(callback);
    }
}
