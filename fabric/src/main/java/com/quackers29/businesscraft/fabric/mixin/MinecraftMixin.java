package com.quackers29.businesscraft.fabric.mixin;

import com.quackers29.businesscraft.fabric.event.FabricClientEventHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fabric API has no client level change event; this reports the level being left on a
 * dimension change.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow
    @Nullable
    public ClientLevel level;

    @Inject(method = "setLevel", at = @At("HEAD"))
    private void businesscraft$onSetLevel(ClientLevel newLevel, CallbackInfo ci) {
        if (this.level != null && this.level != newLevel) {
            FabricClientEventHooks.dispatchClientLevelUnload(this.level);
        }
    }
}
