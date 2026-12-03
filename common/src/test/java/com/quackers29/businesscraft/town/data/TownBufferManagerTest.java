package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.SimpleItemHandlers;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hopper handler and town buffer storage must never overwrite each other with stale contents. */
class TownBufferManagerTest {
    private ProductionTestEnv env;
    private ItemHandlerHelper savedHandlers;
    private Town town;
    private TownBufferManager manager;
    private SimpleContainer hopperView;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp(@TempDir Path dir) {
        env = ProductionTestEnv.install(dir);
        savedHandlers = PlatformAccess.itemHandlers;
        PlatformAccess.itemHandlers = new SimpleItemHandlers();
        town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Buffer");
        town.getPaymentBoard().addToBuffer(McIds.id(Items.EMERALD), 10);
        manager = new TownBufferManager(() -> town, () -> { });
        manager.onTownBufferChanged();
        hopperView = (SimpleContainer) manager.getBufferHandler();
    }

    @AfterEach
    void tearDown() {
        PlatformAccess.itemHandlers = savedHandlers;
        env.close();
    }

    private long stored(net.minecraft.world.item.Item item) {
        return town.getPaymentBoard().getBufferStorageSlots().getTotalCount(McIds.id(item));
    }

    @Test
    void withdrawalIsNotDuplicatedByTheNextHopperPull() {
        assertTrue(town.getPaymentBoard().removeFromBuffer(McIds.id(Items.EMERALD), 6));
        manager.onTownBufferChanged();

        hopperView.removeItem(0, 1);

        assertEquals(3, stored(Items.EMERALD));
    }

    @Test
    void depositIsNotWipedByTheNextHopperPull() {
        town.getPaymentBoard().addToBuffer(McIds.id(Items.DIAMOND), 5);
        manager.onTownBufferChanged();

        hopperView.removeItem(0, 1);

        assertEquals(9, stored(Items.EMERALD));
        assertEquals(5, stored(Items.DIAMOND));
    }

    @Test
    void tickMirrorsTownChangesEvenWhenTheHandlerIsNotNearlyEmpty() {
        town.getPaymentBoard().addToBuffer(McIds.id(Items.DIAMOND), 5);

        manager.tick();
        hopperView.removeItem(0, 1);

        assertEquals(5, stored(Items.DIAMOND));
    }

    @Test
    void hopperPullKeepsTags() {
        ItemStack named = new ItemStack(Items.IRON_INGOT, 4);
        named.getOrCreateTag().putString("contractId", "abc");
        town.getPaymentBoard().addStackToBuffer(named);
        manager.onTownBufferChanged();

        ItemStack pulled = hopperView.removeItem(1, 1);

        assertEquals("abc", pulled.getTag().getString("contractId"));
        assertEquals("abc", town.getPaymentBoard().getBufferStorageSlots().getSlot(1).getTag().getString("contractId"));
    }

    @Test
    void viewersAreOnlyNotifiedWhenTheHandlerActuallyChanged() {
        java.util.List<Town> notified = new java.util.ArrayList<>();
        TownBufferManager watched = new TownBufferManager(() -> town, () -> { }, notified::add);
        watched.onTownBufferChanged();
        SimpleContainer view = (SimpleContainer) watched.getBufferHandler();

        view.setChanged();
        assertEquals(0, notified.size(), "unchanged slots must not broadcast");

        view.removeItem(0, 4);
        assertEquals(1, notified.size());
    }
}
