package com.quackers29.businesscraft.fabric.mixin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.sounds.SoundEngine;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mixins only fail when the game applies them. This checks without a game that every injector
 * names a method that exists on its target with the parameters the handler expects.
 */
class MixinTargetsTest {
    private static final Map<Class<?>, Class<?>> TARGETS = Map.of(
            KeyboardHandlerMixin.class, KeyboardHandler.class,
            MinecraftMixin.class, Minecraft.class,
            MouseHandlerMixin.class, MouseHandler.class,
            SoundEngineMixin.class, SoundEngine.class);

    @Test
    void theConfigListsExactlyTheMixinsCheckedHere() throws Exception {
        try (Reader reader = new InputStreamReader(
                getClass().getResourceAsStream("/businesscraft.mixins.json"), StandardCharsets.UTF_8)) {
            JsonObject config = JsonParser.parseReader(reader).getAsJsonObject();
            Set<String> listed = new HashSet<>();
            config.getAsJsonArray("client").forEach(name -> listed.add(name.getAsString()));
            config.getAsJsonArray("mixins").forEach(name -> listed.add(name.getAsString()));

            Set<String> checked = new HashSet<>();
            TARGETS.keySet().forEach(mixin -> checked.add(mixin.getSimpleName()));
            assertEquals(checked, listed);
        }
    }

    @Test
    void everyInjectorMatchesATargetMethod() {
        TARGETS.forEach((mixin, target) -> {
            int injectors = 0;
            for (Method handler : mixin.getDeclaredMethods()) {
                Inject inject = handler.getAnnotation(Inject.class);
                if (inject == null) {
                    continue;
                }
                injectors++;
                Class<?>[] params = handler.getParameterTypes();
                assertEquals(CallbackInfo.class, params[params.length - 1], handler.getName());
                Class<?>[] expected = Arrays.copyOf(params, params.length - 1);
                for (String name : inject.method()) {
                    assertTrue(Arrays.stream(target.getDeclaredMethods()).anyMatch(
                            m -> m.getName().equals(name) && Arrays.equals(m.getParameterTypes(), expected)),
                            target.getSimpleName() + "." + name + Arrays.toString(expected));
                }
            }
            assertTrue(injectors > 0, mixin.getSimpleName() + " has no injector");
        });
    }
}
