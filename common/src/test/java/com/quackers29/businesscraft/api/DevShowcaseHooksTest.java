package com.quackers29.businesscraft.api;

import com.quackers29.businesscraft.client.showcase.ShowcaseDevHooks;
import com.quackers29.businesscraft.client.showcase.ShowcaseTownNames;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DevShowcaseHooksTest {

    @Test
    void noOpIsPureNoOp() {
        DevShowcaseHooks hooks = DevShowcaseHooks.NO_OP;
        assertFalse(hooks.isShowcaseActive());
        assertNull(hooks.nextTownNameOrNull());
        assertFalse(hooks.useVanillaTouristScreen());
        assertFalse(hooks.suppressTouristHover());
        hooks.onServerSetup();
        hooks.onServerLevelTick(null);
        hooks.onClientTick();
        hooks.onTouristScreenClosed();
    }

    @Test
    void fallsBackToNoOpWhenNoProviderOnClasspath() {
        ClassLoader emptyLoader = new ClassLoader(null) {
        };
        assertSame(DevShowcaseHooks.NO_OP, DevShowcaseHooks.Holder.load(emptyLoader));
    }

    @Test
    void discoversShowcaseProviderOnDevClasspath() {
        DevShowcaseHooks hooks = DevShowcaseHooks.get();
        assertInstanceOf(ShowcaseDevHooks.class, hooks);

        String previous = System.getProperty("businesscraft.showcase");
        try {
            System.clearProperty("businesscraft.showcase");
            assertFalse(hooks.isShowcaseActive());
            assertNull(hooks.nextTownNameOrNull());

            System.setProperty("businesscraft.showcase", "town");
            ShowcaseTownNames.reset();
            assertTrue(hooks.isShowcaseActive());
            assertEquals(ShowcaseTownNames.PRIMARY, hooks.nextTownNameOrNull());
            assertEquals(ShowcaseTownNames.SECONDARY, hooks.nextTownNameOrNull());
        } finally {
            ShowcaseTownNames.reset();
            if (previous == null) {
                System.clearProperty("businesscraft.showcase");
            } else {
                System.setProperty("businesscraft.showcase", previous);
            }
        }
    }
}
