package com.quackers29.businesscraft.block.entity;

import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import java.util.UUID;
import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.SimpleItemHandlers;
import com.quackers29.businesscraft.town.data.TownBufferManager;
import com.quackers29.businesscraft.util.TownInputSlot;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** MA.4: vanilla hoppers work against the Town Centre through its container alone. */
class TownCentreHopperTest {

    @TempDir
    Path tempDir;

    private ItemHandlerHelper previous;
    private TownInterfaceEntity town;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void buildTownCentre() {
        previous = PlatformAccess.itemHandlers;
        PlatformAccess.itemHandlers = new SimpleItemHandlers();
        // No constructor: it needs a registered block entity type. Only the inventory parts are set.
        town = BareWorld.allocate(TownInterfaceEntity.class);
        BareWorld.setField(TownInterfaceEntity.class, town, "itemHandler", PlatformAccess.itemHandlers
                .createFilteredItemStackHandler(1, TownInputSlot::accepts, () -> { }));
        Town founded = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Hopper");
        BareWorld.setField(TownInterfaceEntity.class, town, "bufferManager", new TownBufferManager(() -> founded, () -> { }, t -> { }));
    }

    @AfterEach
    void restore() {
        PlatformAccess.itemHandlers = previous;
    }

    @Test
    void aHopperFeedsOnlyTheInputSlot() {
        try (ProductionTestEnv env = ProductionTestEnv.install(tempDir)) {
            env.loadBundledItems();

            assertTrue(HopperBlockEntity.addItem(null, town, new ItemStack(Items.BREAD, 3), Direction.UP).isEmpty());
            assertEquals(3, town.getItem(0).getCount());
            assertEquals(1, HopperBlockEntity
                    .addItem(null, town, new ItemStack(Items.NETHER_STAR), Direction.NORTH).getCount());
        }
    }

    @Test
    void theClaimBufferRefusesInsertionAndOnlyDrainsFromBelow() {
        assertEquals(2, HopperBlockEntity.addItem(null, town, new ItemStack(Items.BREAD, 2), Direction.DOWN)
                .getCount());

        town.setItem(1, new ItemStack(Items.EMERALD, 5));
        assertArrayEquals(new int[] {0}, town.getSlotsForFace(Direction.NORTH));
        assertEquals(18, town.getSlotsForFace(Direction.DOWN).length);
        assertTrue(town.canTakeItemThroughFace(1, town.getItem(1), Direction.DOWN));
        assertFalse(town.canTakeItemThroughFace(0, town.getItem(0), Direction.DOWN));
        assertEquals(2, town.removeItem(1, 2).getCount());
        assertEquals(3, town.getItem(1).getCount());
    }
}
