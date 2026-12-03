package com.quackers29.businesscraft.menu;

import com.quackers29.businesscraft.config.NetworkConfig;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuValidationTest {
    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void aTargetMustPassEveryCheck() {
        assertTrue(MenuGuards.targetValid(true, true, () -> true, () -> true));
        assertFalse(MenuGuards.targetValid(false, true, () -> true, () -> true), "cross-dimension");
        assertFalse(MenuGuards.targetValid(true, false, () -> true, () -> true), "out of reach");
        assertFalse(MenuGuards.targetValid(true, true, () -> false, () -> true), "unloaded");
        assertFalse(MenuGuards.targetValid(true, true, () -> true, () -> false), "gone");
    }

    @Test
    void theTargetIsNeverLookedUpWhenAnEarlierCheckFails() {
        AtomicInteger chunkChecks = new AtomicInteger();
        AtomicInteger lookups = new AtomicInteger();
        MenuGuards.targetValid(false, true, () -> chunkChecks.incrementAndGet() > 0,
                () -> lookups.incrementAndGet() > 0);
        MenuGuards.targetValid(true, false, () -> chunkChecks.incrementAndGet() > 0,
                () -> lookups.incrementAndGet() > 0);
        assertEquals(0, chunkChecks.get());
        MenuGuards.targetValid(true, true, () -> false, () -> lookups.incrementAndGet() > 0);
        assertEquals(0, lookups.get());
    }

    @Test
    void entityReachFollowsTheConfiguredInteractionReach() {
        double saved = NetworkConfig.get().maxInteractionReach;
        try {
            NetworkConfig.get().maxInteractionReach = 5.0;
            assertTrue(ServerPacketGuards.withinReachDistanceSqr(25.0));
            assertFalse(ServerPacketGuards.withinReachDistanceSqr(25.01));
        } finally {
            NetworkConfig.get().maxInteractionReach = saved;
        }
    }

    /** Menus need a live level to construct, so pin that each one delegates to the shared guard. */
    @ParameterizedTest
    @CsvSource({
            "PaymentBoardMenu, blockMenuValid",
            "TradeMenu, blockMenuValid",
            "ContractBoardMenu, blockMenuValid",
            "TownInterfaceMenu, blockMenuValid",
            "PlatformInterfaceMenu, blockMenuValid",
            "TouristMenu, entityMenuValid"
    })
    void everyMenuStillValidUsesTheSharedGuard(String menu, String guard) throws IOException {
        String source = Files.readString(Path.of("src/main/java/com/quackers29/businesscraft/menu", menu + ".java"));
        int start = source.indexOf("public boolean stillValid(Player player)");
        assertTrue(start >= 0, menu);
        String body = source.substring(start, source.indexOf("\n    }", start));
        assertTrue(body.contains("MenuGuards." + guard), menu + " stillValid: " + body);
    }

    @Test
    void paymentBufferSlotsRefuseSwapAndThrow() {
        for (int slot : new int[] { 0, 17 }) {
            assertTrue(PaymentBoardMenu.isRejectedBufferClick(slot, ClickType.SWAP));
            assertTrue(PaymentBoardMenu.isRejectedBufferClick(slot, ClickType.THROW));
            assertFalse(PaymentBoardMenu.isRejectedBufferClick(slot, ClickType.PICKUP));
            assertFalse(PaymentBoardMenu.isRejectedBufferClick(slot, ClickType.QUICK_MOVE));
        }
        assertFalse(PaymentBoardMenu.isRejectedBufferClick(18, ClickType.SWAP));
        assertFalse(PaymentBoardMenu.isRejectedBufferClick(-999, ClickType.THROW));
    }

    @Test
    void closingTheTradeMenuHandsBackEveryLeftoverStack() {
        SimpleContainer container = new SimpleContainer(2);
        container.setItem(0, new ItemStack(Items.BREAD, 5));
        container.setItem(1, new ItemStack(Items.EMERALD, 3));
        List<ItemStack> returned = new ArrayList<>();

        TradeMenu.drainSlots(List.of(new Slot(container, 0, 0, 0), new Slot(container, 1, 0, 0)), returned::add);

        assertTrue(container.isEmpty());
        assertEquals(2, returned.size());
        assertEquals(5, returned.get(0).getCount());
        assertEquals(3, returned.get(1).getCount());
    }
}
