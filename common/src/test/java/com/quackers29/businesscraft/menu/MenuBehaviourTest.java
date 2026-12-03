package com.quackers29.businesscraft.menu;

import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.api.MenuTypeHelper;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.init.CommonModMenuTypes;
import java.util.List;
import java.util.ArrayList;
import com.quackers29.businesscraft.entity.TouristTradeCatalog.TradeDef;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.SimpleItemHandlers;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Menus built over a player in a bare world: slot layout, shift-clicks, opening data, validity. */
class MenuBehaviourTest {
    private static final BlockPos TOWN = new BlockPos(2, 64, 2);

    private MenuTypeHelper savedMenuTypes;
    private ItemHandlerHelper savedHandlers;
    private Supplier<MenuType<TouristMenu>> savedTourist;
    private Supplier<MenuType<PlatformInterfaceMenu>> savedPlatform;
    private BareWorld.BareLevel level;
    private BareWorld.BarePlayer player;
    private Inventory inventory;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedMenuTypes = PlatformAccess.menuTypes;
        savedHandlers = PlatformAccess.itemHandlers;
        savedTourist = CommonModMenuTypes.TOURIST_MENU;
        savedPlatform = CommonModMenuTypes.PLATFORM_INTERFACE_MENU;
        PlatformAccess.menuTypes = (MenuTypeHelper) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { MenuTypeHelper.class }, (proxy, method, args) -> null);
        PlatformAccess.itemHandlers = new SimpleItemHandlers();
        CommonModMenuTypes.TOURIST_MENU = () -> null;
        CommonModMenuTypes.PLATFORM_INTERFACE_MENU = () -> null;
        level = BareWorld.level(null);
        player = BareWorld.player(level);
        inventory = new Inventory(player);
    }

    @AfterEach
    void restore() {
        PlatformAccess.menuTypes = savedMenuTypes;
        PlatformAccess.itemHandlers = savedHandlers;
        CommonModMenuTypes.TOURIST_MENU = savedTourist;
        CommonModMenuTypes.PLATFORM_INTERFACE_MENU = savedPlatform;
    }

    private static FriendlyByteBuf posData(BlockPos pos) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeBlockPos(pos);
        return buf;
    }

    @Test
    void shiftClickMovesPlayerItemsToTheTradeInputOnly() {
        inventory.setItem(9, new ItemStack(Items.BREAD, 12));
        TradeMenu menu = new TradeMenu(1, inventory, TOWN);
        assertEquals(38, menu.slots.size());

        menu.quickMoveStack(player, 2);

        assertEquals(12, menu.getInputSlot().getItem().getCount());
        assertTrue(menu.getOutputSlot().getItem().isEmpty());
        assertTrue(inventory.getItem(9).isEmpty());
        assertEquals(TOWN, menu.getTownBlockPos());
    }

    @Test
    void paymentBufferNeverAcceptsShiftClickedPlayerItems() {
        inventory.setItem(9, new ItemStack(Items.BREAD, 12));
        PaymentBoardMenu menu = new PaymentBoardMenu(1, inventory, new SimpleItemHandlers().createItemStackHandler(18));
        assertEquals(54, menu.slots.size());

        assertTrue(menu.quickMoveStack(player, 18).isEmpty());

        assertEquals(12, inventory.getItem(9).getCount());
        assertTrue(menu.slots.subList(0, 18).stream().noneMatch(slot -> slot.hasItem()));
    }

    @Test
    void menusReadTheTownPositionFromTheirOpeningData() {
        assertEquals(TOWN, new TradeMenu(1, inventory, posData(TOWN)).getTownBlockPos());
        assertEquals(TOWN, new ContractBoardMenu(1, inventory, posData(TOWN)).getTownBlockPos());
        assertEquals(TOWN, new PlatformInterfaceMenu(1, inventory, posData(TOWN)).getBlockPos());
        BareWorld.setClientSide(level);
        assertEquals(TOWN, new TownInterfaceMenu(1, inventory, posData(TOWN)).getBlockPos());
    }

    @Test
    void blockMenusCloseWhenTheTownChunkIsNotLoaded() {
        assertFalse(new TradeMenu(1, inventory, TOWN).stillValid(player));
        assertFalse(new ContractBoardMenu(1, inventory, TOWN).stillValid(player));
        assertFalse(new PlatformInterfaceMenu(1, inventory, TOWN).stillValid(player));
    }

    @Test
    void theClientTouristMenuShowsTheOpeningSnapshot() {
        TouristScreenData data = new TouristScreenData("Home", "Away", false, "Hiker", "Look", "Sam", "default",
                new int[] { 100, 500 }, 3, 70_000, 5, 120, 600, true, java.util.List.of());
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        data.write(buf);

        TouristMenu menu = new TouristMenu(1, inventory, buf);

        assertEquals("Home", menu.origin());
        assertEquals("Away", menu.destination());
        assertEquals(3, menu.level());
        assertEquals(70_000, menu.distanceMeters());
        assertEquals(120, menu.journeySeconds());
        assertEquals(600, menu.remainingSeconds());
        assertTrue(menu.stationary());
        assertFalse(menu.anyTown());
        assertTrue(menu.quickMoveStack(player, 0).isEmpty());
        assertFalse(menu.clickMenuButton(player, 0), "the client never trades on its own");
    }

    @Test
    void theClientTouristMenuShowsOnlyTheSyncedRows_andKeepsAllMaskBits() {
        List<TradeDef> rows = new ArrayList<>();
        for (int i = 1; i <= 31; i++) {
            rows.add(new TradeDef("server" + i, Items.BREAD, i, Items.TORCH, 1, 1, 0.05f, "Torch " + i, "detail"));
        }
        int used = (1 << 30) | (1 << 15) | 1;
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new TouristScreenData("Home", "Away", false, "Pilgrim", "Desert Guide", "Sam", "desert_guide",
                new int[] { 500 }, 1, 10, used, 0, 0, true, rows).write(buf);

        TouristMenu menu = new TouristMenu(1, inventory, buf);

        assertEquals(rows, menu.deals(), "no tourist_trades.csv is loaded here");
        assertEquals(used, menu.usesMask());
        // vanilla sends data slots as signed shorts
        menu.setData(TouristMenu.DATA_USES, (short) (used & 0xFFFF));
        menu.setData(TouristMenu.DATA_USES_HI, (short) (used >>> 16));
        assertEquals(used, menu.usesMask());
    }
}
