package com.quackers29.businesscraft.util;

import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: loader item handler parity and the Town Centre input slot. */
class ItemHandlerParityTest {

    @TempDir
    Path tempDir;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    /** A handler that is not a vanilla Container, like Forge's ItemStackHandler. */
    private static ItemHandlerHelper arrayHelper() {
        return (ItemHandlerHelper) Proxy.newProxyInstance(ItemHandlerParityTest.class.getClassLoader(),
                new Class<?>[] { ItemHandlerHelper.class }, (proxy, method, args) -> {
                    ItemStack[] slots = (ItemStack[]) args[0];
                    return switch (method.getName()) {
                        case "getSlots" -> slots.length;
                        case "getStackInSlot" -> slots[(int) args[1]];
                        case "setStackInSlot" -> {
                            slots[(int) args[1]] = (ItemStack) args[2];
                            yield null;
                        }
                        default -> throw new UnsupportedOperationException(method.getName());
                    };
                });
    }

    @Test
    void handlerSlots_reachNonContainerHandlers() {
        ItemHandlerHelper helper = arrayHelper();
        ItemStack[] handler = new ItemStack[3];
        Arrays.fill(handler, ItemStack.EMPTY);
        assertTrue(HandlerSlots.isEmpty(helper, handler));

        HandlerSlots.set(helper, handler, 2, new ItemStack(Items.EMERALD, 5));

        assertFalse(HandlerSlots.isEmpty(helper, handler));
        assertEquals(5, HandlerSlots.get(helper, handler, 2).getCount());
        assertTrue(HandlerSlots.get(helper, handler, 3).isEmpty());
        HandlerSlots.clear(helper, handler);
        assertTrue(HandlerSlots.isEmpty(helper, handler));
    }

    @Test
    void bufferContainer_refusesInsertionButAllowsExtraction() {
        AtomicInteger changes = new AtomicInteger();
        SimpleContainer buffer = VanillaContainerHandlers.extractionOnly(2, changes::incrementAndGet);
        ItemStack offered = new ItemStack(Items.EMERALD, 4);

        assertFalse(buffer.canPlaceItem(0, offered));
        assertEquals(4, VanillaContainerHandlers.insert(buffer, 0, offered, false).getCount());
        assertEquals(4, buffer.addItem(offered).getCount());
        assertTrue(buffer.isEmpty());

        buffer.setItem(0, new ItemStack(Items.EMERALD, 4)); // the mod itself fills it
        assertEquals(3, VanillaContainerHandlers.extract(buffer, 0, 3, false).getCount());
        assertEquals(1, buffer.getItem(0).getCount());
        assertTrue(changes.get() >= 2);
    }

    @Test
    void extract_ignoresNonPositiveAmounts() {
        SimpleContainer container = new SimpleContainer(1);
        container.setItem(0, new ItemStack(Items.EMERALD, 4));

        assertTrue(VanillaContainerHandlers.extract(container, 0, 0, false).isEmpty());
        assertTrue(VanillaContainerHandlers.extract(container, 0, -5, false).isEmpty());
        assertEquals(4, container.getItem(0).getCount());
    }

    @Test
    void deserialize_clearsSlotsMissingFromTheSavedData() {
        SimpleContainer saved = new SimpleContainer(3);
        saved.setItem(1, new ItemStack(Items.BREAD, 2));
        CompoundTag tag = VanillaContainerHandlers.serialize(saved);
        SimpleContainer target = new SimpleContainer(3);
        target.setItem(0, new ItemStack(Items.EMERALD, 9));

        VanillaContainerHandlers.deserialize(target, tag);
        assertTrue(target.getItem(0).isEmpty());
        assertEquals(2, target.getItem(1).getCount());

        VanillaContainerHandlers.deserialize(target, new CompoundTag());
        assertTrue(target.isEmpty());
    }

    @Test
    void inputSlot_takesOnlyPlainResourcesAndContractCargo() {
        try (ProductionTestEnv env = ProductionTestEnv.install(tempDir)) {
            env.loadBundledItems();

            assertTrue(TownInputSlot.accepts(new ItemStack(Items.BREAD)));
            assertFalse(TownInputSlot.accepts(new ItemStack(Items.NETHER_STAR)));
            assertFalse(TownInputSlot.accepts(new ItemStack(Items.DIAMOND_SWORD)));
            ItemStack enchanted = new ItemStack(Items.BREAD);
            enchanted.enchant(Enchantments.VANISHING_CURSE, 1);
            assertFalse(TownInputSlot.accepts(enchanted));
            ItemStack cargo = ContractItemHelper.createContractItem("food", 1, UUID.randomUUID(),
                    UUID.randomUUID(), "Dest", "Source");
            assertTrue(TownInputSlot.accepts(cargo));
            assertFalse(TownInputSlot.accepts(ItemStack.EMPTY));

            SimpleContainer input = VanillaContainerHandlers.filtered(1, TownInputSlot::accepts, null);
            assertEquals(1, VanillaContainerHandlers.insert(input, 0, enchanted, false).getCount());
            assertTrue(VanillaContainerHandlers.insert(input, 0, new ItemStack(Items.BREAD), false).isEmpty());
        }
    }
}
