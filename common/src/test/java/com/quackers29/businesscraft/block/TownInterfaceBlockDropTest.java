package com.quackers29.businesscraft.block;

import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.data.SlotBasedStorage;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Breaking a Town Centre drops its Payment Board buffer instead of deleting it with the town. */
class TownInterfaceBlockDropTest {

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void drainBufferStacksReturnsEveryNonEmptySlotAndClearsBuffer() {
        SlotBasedStorage buffer = new SlotBasedStorage(18);
        ItemStack tagged = new ItemStack(Items.PAPER, 3);
        tagged.getOrCreateTag().putString("contractId", "abc-123");
        buffer.setSlot(0, new ItemStack(Items.EMERALD, 12));
        buffer.setSlot(5, tagged);

        List<ItemStack> drained = TownInterfaceBlock.drainBufferStacks(buffer);
        assertEquals(2, drained.size());
        assertEquals(Items.EMERALD, drained.get(0).getItem());
        assertEquals(12, drained.get(0).getCount());
        assertEquals(Items.PAPER, drained.get(1).getItem());
        assertEquals(3, drained.get(1).getCount());
        assertEquals("abc-123", drained.get(1).getOrCreateTag().getString("contractId"));

        // Buffer is now completely empty so items cannot be duplicated
        for (int i = 0; i < buffer.getSlotCount(); i++) {
            assertTrue(buffer.getSlot(i).isEmpty());
        }
        assertTrue(TownInterfaceBlock.drainBufferStacks(buffer).isEmpty());
        assertTrue(TownInterfaceBlock.drainBufferStacks(null).isEmpty());
    }
}
