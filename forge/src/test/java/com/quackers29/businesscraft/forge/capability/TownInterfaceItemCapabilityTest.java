package com.quackers29.businesscraft.forge.capability;

import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.forge.ForgeBootstrap;
import com.quackers29.businesscraft.forge.platform.ForgeItemHandlerHelper;
import com.quackers29.businesscraft.town.data.TownBufferManager;
import com.quackers29.businesscraft.util.ContractItemHelper;
import com.quackers29.businesscraft.util.TownInputSlot;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.items.IItemHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownInterfaceItemCapabilityTest {

    private ItemHandlerHelper previous;
    private TownInterfaceEntity town;
    private TownInterfaceItemCapability capability;

    @BeforeAll
    static void boot() {
        ForgeBootstrap.init();
    }

    @BeforeEach
    void buildTownCentre() throws ReflectiveOperationException {
        previous = PlatformAccess.itemHandlers;
        PlatformAccess.itemHandlers = new ForgeItemHandlerHelper();
        // No constructor: it needs a registered block entity type. Only the inventory parts are set.
        Unsafe unsafe = unsafe();
        town = (TownInterfaceEntity) unsafe.allocateInstance(TownInterfaceEntity.class);
        capability = new TownInterfaceItemCapability(town); // before the fields exist, as in the constructor
        set(unsafe, "itemHandler", PlatformAccess.itemHandlers
                .createFilteredItemStackHandler(1, TownInputSlot::accepts, () -> { }));
        Town founded = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Hopper");
        set(unsafe, "bufferManager", new TownBufferManager(() -> founded, () -> { }, t -> { }));
    }

    @AfterEach
    void restore() {
        PlatformAccess.itemHandlers = previous;
    }

    private static Unsafe unsafe() throws ReflectiveOperationException {
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (Unsafe) field.get(null);
    }

    private void set(Unsafe unsafe, String name, Object value) throws NoSuchFieldException {
        unsafe.putObject(town, unsafe.objectFieldOffset(TownInterfaceEntity.class.getDeclaredField(name)), value);
    }

    private IItemHandler handler(Direction side) {
        // ForgeCapabilities itself needs the mod loader's class transformer, so ask for the face directly
        return capability.handlerFor(side).orElseThrow(AssertionError::new);
    }

    /** Contract cargo is accepted without the resource tables, which loader tests do not load. */
    private static ItemStack cargo(int count) {
        ItemStack stack = ContractItemHelper.createContractItem("food", count, UUID.randomUUID(),
                UUID.randomUUID(), "Dest", "Source");
        stack.setCount(count);
        return stack;
    }

    /** Anything carrying item data is refused before the resource tables are consulted. */
    private static ItemStack renamed() {
        return new ItemStack(Items.DIRT).setHoverName(Component.literal("Keepsake"));
    }

    @Test
    void sidesAndTheNullSideFeedTheInputSlotWithoutTakingFromIt() {
        for (Direction side : new Direction[] {Direction.UP, Direction.EAST, null}) {
            IItemHandler input = handler(side);
            assertEquals(1, input.getSlots());
            assertEquals(1, input.insertItem(0, renamed(), false).getCount());
            town.setItem(0, ItemStack.EMPTY);
            assertTrue(input.insertItem(0, cargo(1), false).isEmpty());
            assertTrue(input.extractItem(0, 1, false).isEmpty(), "the input slot cannot be drained");
        }
        assertEquals(1, town.getItem(0).getCount());
    }

    @Test
    void belowDrainsTheClaimBufferAndNeverInserts() {
        town.setItem(1, new ItemStack(Items.EMERALD, 5));
        IItemHandler buffer = handler(Direction.DOWN);

        assertEquals(18, buffer.getSlots());
        assertEquals(1, buffer.insertItem(1, cargo(1), false).getCount());
        assertEquals(2, buffer.extractItem(0, 2, true).getCount());
        assertEquals(5, town.getItem(1).getCount(), "simulating changes nothing");
        assertEquals(2, buffer.extractItem(0, 2, false).getCount());
        assertEquals(3, town.getItem(1).getCount());
    }

    @Test
    void invalidationDropsTheHandlers() {
        handler(Direction.DOWN);

        capability.invalidate();

        assertFalse(capability.handlerFor(Direction.DOWN).isPresent());
        assertFalse(capability.handlerFor(Direction.UP).isPresent());
    }
}
