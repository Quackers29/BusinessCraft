package com.quackers29.businesscraft.fabric.mixin;

import com.quackers29.businesscraft.fabric.event.FabricClientEventHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mirrors Forge's {@code InputEvent.MouseScrollingEvent} on Fabric without replacing GLFW's scroll callback.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void businesscraft$onMouseScroll(long windowPointer, double xOffset, double yOffset, CallbackInfo ci) {
        if (windowPointer == this.minecraft.getWindow().getWindow()) {
            if (FabricClientEventHooks.dispatchMouseScroll(yOffset)) {
                ci.cancel();
            }
        }
    }
}
