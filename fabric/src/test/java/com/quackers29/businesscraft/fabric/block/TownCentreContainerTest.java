package com.quackers29.businesscraft.fabric.block;

import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.fabric.FabricTestBootstrap;
import com.quackers29.businesscraft.fabric.platform.FabricItemHandlerHelper;
import com.quackers29.businesscraft.town.data.TownBufferManager;
import com.quackers29.businesscraft.util.ContractItemHelper;
import com.quackers29.businesscraft.util.TownInputSlot;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Town Centre as a vanilla container over the Fabric item handlers. */
class TownCentreContainerTest {

    private ItemHandlerHelper previous;
    private TownInterfaceEntity town;

    @BeforeAll
    static void boot() {
        FabricTestBootstrap.init();
    }

    @BeforeEach
    void buildTownCentre() throws ReflectiveOperationException {
        previous = PlatformAccess.itemHandlers;
        PlatformAccess.itemHandlers = new FabricItemHandlerHelper();
        // No constructor: it needs a registered block entity type. Only the inventory parts are set.
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Unsafe unsafe = (Unsafe) field.get(null);
        town = (TownInterfaceEntity) unsafe.allocateInstance(TownInterfaceEntity.class);
        set(unsafe, "itemHandler", PlatformAccess.itemHandlers
                .createFilteredItemStackHandler(1, TownInputSlot::accepts, () -> { }));
        Town founded = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Hopper");
        set(unsafe, "bufferManager", new TownBufferManager(() -> founded, () -> { }, t -> { }));
    }

    @AfterEach
    void restore() {
        PlatformAccess.itemHandlers = previous;
    }

    private void set(Unsafe unsafe, String name, Object value) throws NoSuchFieldException {
        unsafe.putObject(town, unsafe.objectFieldOffset(TownInterfaceEntity.class.getDeclaredField(name)), value);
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
    void aHopperFeedsTheInputSlotAndCannotFillTheBuffer() {
        assertEquals(1, HopperBlockEntity.addItem(null, town, renamed(), Direction.UP).getCount());
        assertTrue(HopperBlockEntity.addItem(null, town, cargo(1), Direction.UP).isEmpty());
        assertEquals(1, town.getItem(0).getCount());
        assertEquals(1, HopperBlockEntity.addItem(null, town, cargo(1), Direction.DOWN).getCount());
    }

    @Test
    void theBufferCanBeDrained() {
        town.setItem(1, new ItemStack(Items.EMERALD, 5));

        assertEquals(2, town.removeItem(1, 2).getCount());
        assertEquals(3, town.getItem(1).getCount());
    }
}
