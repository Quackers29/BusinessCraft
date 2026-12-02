package com.quackers29.businesscraft.fabric.mixin;

import com.quackers29.businesscraft.entity.TouristVehicleSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Client-only filter for tourist vehicle loop sounds on Fabric (mirrors {@code ForgeTouristSoundEvents}).
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void businesscraft$suppressTouristVehicleSound(SoundInstance sound, CallbackInfo ci) {
        if (sound == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        if (TouristVehicleSounds.shouldSuppressAt(
                sound.getLocation(),
                sound.getX(),
                sound.getY(),
                sound.getZ(),
                minecraft.level)) {
            ci.cancel();
        }
    }
}
