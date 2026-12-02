package com.quackers29.businesscraft.forge.event;

import com.quackers29.businesscraft.forge.ForgeBootstrap;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.event.level.LevelEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ForgeEventCallbackHandlerTest {

    @BeforeAll
    static void boot() {
        ForgeBootstrap.init();
    }

    @Test
    void unloadingSomethingThatIsNotALevelRunsNoCallback() {
        List<Object> unloaded = new ArrayList<>();
        ForgeEventCallbackHandler.registerLevelUnloadCallback(unloaded::add);
        LevelAccessor accessor = (LevelAccessor) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { LevelAccessor.class }, (proxy, method, args) -> null);

        ForgeEventCallbackHandler.onLevelUnload(new LevelEvent.Unload(accessor));

        assertEquals(List.of(), unloaded);
    }
}
