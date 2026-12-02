package com.quackers29.businesscraft.menu;

import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class MenuSyncTest {

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void reconnectedBufferSlotKeepsItsMenuIndex() {
        SimpleContainer container = new SimpleContainer(3);
        List<Slot> slots = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            slots.add(new Slot(container, i, 0, 0));
        }
        Slot replacement = new Slot(container, 2, 0, 0);

        PaymentBoardMenu.replaceSlot(slots, 2, replacement);

        assertSame(replacement, slots.get(2));
        assertEquals(2, replacement.index);
    }

    @Test
    void maxTouristsContainerValueFollowsTownAndConfig() {
        assertEquals(12, TownInterfaceMenu.maxTouristsDataValue(12, 1000));
        assertEquals(7, TownInterfaceMenu.maxTouristsDataValue(12, 7));
        assertEquals(0, TownInterfaceMenu.maxTouristsDataValue(0, 1000));
        assertEquals(Short.MAX_VALUE, TownInterfaceMenu.maxTouristsDataValue(100_000, 100_000));
    }
}
