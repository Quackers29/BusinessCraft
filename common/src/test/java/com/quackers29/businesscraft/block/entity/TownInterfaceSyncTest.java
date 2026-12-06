package com.quackers29.businesscraft.block.entity;

import com.quackers29.businesscraft.data.TradeBudgetSavedData;
import com.quackers29.businesscraft.economy.TradeBudgetLedger;
import com.quackers29.businesscraft.network.packets.storage.BuyResourcePacket;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.mc.McCoords;
import net.minecraft.resources.ResourceLocation;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.api.BlockEntityHelper;
import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.api.MenuTypeHelper;
import com.quackers29.businesscraft.api.NetworkMessages;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.menu.TownInterfaceMenu;
import com.quackers29.businesscraft.menu.TradeMenu;
import com.quackers29.businesscraft.network.packets.ui.OpenTradeMenuPacket;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.CommonPackets;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.PacketDescriptor;
import com.quackers29.businesscraft.network.packets.ProductionViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.UpgradeViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.storage.BufferStoragePacket;
import com.quackers29.businesscraft.network.packets.storage.TradeResourcePacket;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.SimpleItemHandlers;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How often the Town Interface syncs to clients, and what its update tag carries. */
class TownInterfaceSyncTest {
    private static final BlockPos POS = BlockPos.ZERO;

    private ProductionTestEnv env;
    private ItemHandlerHelper savedHandlers;
    private BlockEntityHelper savedBlockEntities;
    private MenuTypeHelper savedMenuTypes;
    private NetworkMessages savedMessages;
    private boolean savedTrading;
    private BareWorld.BareLevel level;
    private Town town;
    private CountingEntity entity;

    /** Counts full client syncs; the real one needs a running server's player list. */
    private static final class CountingEntity extends TownInterfaceEntity {
        int fullSyncs;

        CountingEntity() {
            super(POS, Blocks.AIR.defaultBlockState());
        }

        @Override
        public void setChanged() {
            fullSyncs++;
        }
    }

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp(@TempDir Path dir) {
        GlobalMarket.get().reset();
        env = ProductionTestEnv.install(dir);
        env.loadBundledItems();
        savedHandlers = PlatformAccess.itemHandlers;
        savedBlockEntities = PlatformAccess.blockEntities;
        savedMenuTypes = PlatformAccess.menuTypes;
        savedMessages = PlatformAccess.networkMessages;
        savedTrading = EconomyConfig.get().tradingEnabled;
        PlatformAccess.itemHandlers = new SimpleItemHandlers() {
            @Override
            public Object serializeNBT(Object handler) {
                return new CompoundTag();
            }

            @Override
            public void deserializeNBT(Object handler, Object tag) {
            }
        };
        PlatformAccess.blockEntities = stub(BlockEntityHelper.class);
        PlatformAccess.menuTypes = stub(MenuTypeHelper.class);
        PlatformAccess.networkMessages = stub(NetworkMessages.class);

        level = BareWorld.level(new DimensionDataStorage(dir.toFile(), DataFixers.getDataFixer()));
        town = new Town(UUID.randomUUID(), POS, "Syncford");
        TownManager.get(level).addExistingTown(town);

        entity = new CountingEntity();
        entity.setLevel(level);
        BareWorld.setField(TownInterfaceEntity.class, entity, "townId", town.getId());
        level.loaded.put(POS, entity);
        entity.fullSyncs = 0;
    }

    @AfterEach
    void tearDown() {
        TownManager.clearInstances();
        PlatformAccess.itemHandlers = savedHandlers;
        PlatformAccess.blockEntities = savedBlockEntities;
        PlatformAccess.menuTypes = savedMenuTypes;
        PlatformAccess.networkMessages = savedMessages;
        EconomyConfig.get().tradingEnabled = savedTrading;
        env.close();
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, args) -> null);
    }

    private static void run(BCPacket packet, ServerPlayer player) {
        @SuppressWarnings("unchecked")
        PacketDescriptor<BCPacket> descriptor = (PacketDescriptor<BCPacket>) CommonPackets.descriptorFor(packet);
        descriptor.handler().accept(packet, new PacketContext() {
            @Override
            public ServerPlayer sender() {
                return player;
            }

            @Override
            public PacketDescriptor.Direction direction() {
                return PacketDescriptor.Direction.C2S;
            }

            @Override
            public void enqueueWork(Runnable work) {
                work.run();
            }
        });
    }

    private BareWorld.BarePlayer player() {
        BareWorld.BarePlayer player = BareWorld.player(level);
        BareWorld.setField(Player.class, player, "inventory", new Inventory(player));
        return player;
    }

    @Test
    void drainingTheInputSlotMarksTheSaveButLeavesTheClientSyncToTheCoalescer() {
        long before = town.getResourceCount("food");
        entity.setItem(0, new ItemStack(Items.BREAD, 5));
        entity.fullSyncs = 0;
        level.savedMarks.clear();

        for (int tick = 0; tick < 5; tick++) {
            entity.processResourcesInSlot();
        }

        assertEquals(before + 5, town.getResourceCount("food"));
        assertTrue(entity.getItem(0).isEmpty());
        assertEquals(0, entity.fullSyncs, "no immediate sync per drained item");
        assertEquals(5, level.savedMarks.size(), "every drained item still marks the save");
    }

    @Test
    void aBufferWithdrawalSendsNoBlockUpdateOfItsOwn() {
        town.getPaymentBoard().addToBuffer(McIds.id(Items.EMERALD), 4);
        BareWorld.BarePlayer player = player();

        run(new BufferStoragePacket(POS, new ItemStack(Items.EMERALD, 4), 0, false), player);

        assertEquals(4, player.getInventory().countItem(Items.EMERALD));
        assertTrue(entity.fullSyncs > 0, "the town data sync still runs");
        assertEquals(0, level.blockUpdates.size(), "the block update belongs to setChanged alone");
    }

    @Test
    void aTradeSyncsTheTownOnce() {
        EconomyConfig.get().tradingEnabled = true;
        fundTown(2000);
        GlobalMarket.get().setPrice("food", 1f);
        BareWorld.BarePlayer player = player();
        TradeMenu menu = new TradeMenu(1, player.getInventory(), POS);
        menu.getInputSlot().set(new ItemStack(Items.BREAD, 3));
        BareWorld.setField(Player.class, player, "containerMenu", menu);
        long before = town.getResourceCount("food");

        run(new TradeResourcePacket(POS, new ItemStack(Items.BREAD, 3), TradeMenu.SLOT_INPUT), player);

        assertEquals(before + 3, town.getResourceCount("food"));
        assertEquals(1, entity.fullSyncs);
        assertEquals(0, level.blockUpdates.size());
    }

    @Test
    void theMenuSyncsTheServersTradingToggle() {
        TownInterfaceMenu menu = new TownInterfaceMenu(1, player().getInventory(), POS);

        EconomyConfig.get().tradingEnabled = false;
        assertFalse(menu.isTradingEnabled());
        EconomyConfig.get().tradingEnabled = true;
        assertTrue(menu.isTradingEnabled());
    }

    @Test
    void theTradeScreenIsNotOpenedWhileTradingIsOff() {
        EconomyConfig.get().tradingEnabled = false;
        BareWorld.BarePlayer player = player();

        run(new OpenTradeMenuPacket(POS), player);

        assertEquals(List.of("Trading is disabled in config"), player.messages);
    }

    /** The test item registry lists no items, so expansion finds no variants; add them by hand. */
    private static void listIronEquivalents() {
        var equivalents = ResourceRegistry.get("iron").getEquivalents();
        equivalents.put(ResourceId.parse("iron_block"), 9f);
        equivalents.put(ResourceId.parse("iron_nugget"), 1f / 9f);
    }

    @Test
    void theInputSlotCreditsAnEquivalentItemToItsResource() {
        listIronEquivalents();
        long before = town.getResourceCount("wood");
        entity.setItem(0, new ItemStack(Items.IRON_BLOCK, 1));
        entity.processResourcesInSlot();
        entity.setItem(0, new ItemStack(Items.IRON_NUGGET, 9));
        for (int tick = 0; tick < 9; tick++) {
            entity.processResourcesInSlot();
        }

        assertEquals(10, town.getResourceCount("iron"), "a block is nine units, nine nuggets are one");
        assertEquals(before, town.getResourceCount("wood"));
    }

    @Test
    void aSaleIsStockedAndPaidAtTheItemsUnitValue() {
        fundTown(2000);
        listIronEquivalents();
        EconomyConfig.get().tradingEnabled = true;
        long stock = midTarget("iron"); // inside the target range
        town.addResource("iron", stock);
        BareWorld.BarePlayer player = player();
        TradeMenu menu = new TradeMenu(1, player.getInventory(), POS);
        menu.getInputSlot().set(new ItemStack(Items.IRON_BLOCK, 2));
        BareWorld.setField(Player.class, player, "containerMenu", menu);
        float unitPrice = GlobalMarket.get().getPrice("iron");

        run(new TradeResourcePacket(POS, new ItemStack(Items.IRON_BLOCK, 2), TradeMenu.SLOT_INPUT), player);

        assertEquals(stock + 18, town.getResourceCount("iron"));
        // 18 units at 0.75 of the price, less the drop the sale causes: 26.7, rounded down
        assertEquals(2f, unitPrice);
        assertEquals(1974, town.getResourceCount("money"));
        assertTrue(GlobalMarket.get().getPrice("iron") < unitPrice, "the sale lowers the global price");
    }

    /** Halfway between the town's buy and sell targets, where its price factor is 1. */
    private long midTarget(String resourceId) {
        double[] targets = town.getReserves().targets(resourceId);
        return Math.round((targets[0] + targets[1]) / 2);
    }

    private BareWorld.BarePlayer trader(int emeralds) {
        EconomyConfig.get().tradingEnabled = true;
        BareWorld.BarePlayer player = player();
        player.getInventory().add(new ItemStack(Items.EMERALD, emeralds));
        BareWorld.setField(Player.class, player, "containerMenu", new TradeMenu(1, player.getInventory(), POS));
        return player;
    }

    @Test
    void aPurchaseMovesStockAndCurrencyAtTheMarketPrice() {
        fundTown(2000);
        long stock = midTarget("food"); // inside the target range
        town.addResource("food", stock - town.getResourceCount("food"));
        GlobalMarket.get().setPrice("food", 0.5f);
        BareWorld.BarePlayer player = trader(64);

        run(new BuyResourcePacket(POS, "minecraft:bread", 15), player);

        assertEquals(stock - 15, town.getResourceCount("food"));
        assertEquals(2010, town.getResourceCount("money"), "7.5 at 1.25 of the price rounds up");
        assertEquals(54, player.getInventory().countItem(Items.EMERALD));
        assertTrue(GlobalMarket.get().getPrice("food") > 0.5f, "the purchase raises the global price");
        assertEquals(15, player.getInventory().countItem(Items.BREAD));
        assertEquals(10, spent(player), "the purchase counts its emeralds");
    }

    @Test
    void aRefusedPurchaseChangesNothingAndUsesNoBudget() {
        fundTown(2000);
        town.addResource("food", 10 - town.getResourceCount("food"));
        GlobalMarket.get().setPrice("food", 1f);
        BareWorld.BarePlayer player = trader(3);

        run(new BuyResourcePacket(POS, "minecraft:bread", 5), player); // too dear
        run(new BuyResourcePacket(POS, "minecraft:bread", 11), player); // more than stocked
        run(new BuyResourcePacket(POS, "minecraft:emerald", 1), player); // the currency
        run(new BuyResourcePacket(POS, "minecraft:bread", 0), player);
        run(new BuyResourcePacket(POS, "minecraft:bread", BuyResourcePacket.MAX_COUNT + 1), player);

        assertEquals(10, town.getResourceCount("food"));
        assertEquals(2000, town.getResourceCount("money"));
        assertEquals(3, player.getInventory().countItem(Items.EMERALD));
        assertEquals(0, player.getInventory().countItem(Items.BREAD));
        assertEquals(0, spent(player));
    }

    @Test
    void aPurchaseNeedsAnOpenTradeMenu() {
        town.addResource("food", 10);
        BareWorld.BarePlayer player = trader(10);
        BareWorld.setField(Player.class, player, "containerMenu", new TownInterfaceMenu(1, player.getInventory(), POS));

        run(new BuyResourcePacket(POS, "minecraft:bread", 1), player);

        assertEquals(10, town.getResourceCount("food"));
        assertEquals(10, player.getInventory().countItem(Items.EMERALD));
    }

    private int spent(ServerPlayer player) {
        return TradeBudgetSavedData.spent(level, player.getUUID(), town.getId());
    }

    /** Gives the town its 2000 storage cap and this many emeralds, so players have a budget there. */
    private void fundTown(long emeralds) {
        env.loadBundledRegistries();
        town.getUpgrades().unlockNode("basic_settlement");
        town.addResource("money", emeralds - town.getResourceCount("money"));
        assertEquals(2000f, town.getStorageCap("money"));
    }

    @Test
    void salesAndPurchasesShareOneDailyBudgetThatResetsNextDay() {
        fundTown(250); // a budget of 8
        town.addResource("food", 1900); // overflowing, so loaves are cheap
        GlobalMarket.get().setPrice("food", 4f);
        BareWorld.BarePlayer player = trader(64);
        TradeMenu menu = (TradeMenu) player.containerMenu;

        run(new BuyResourcePacket(POS, "minecraft:bread", 1), player); // 4 x ~0.6 x 1.25: 4
        int bought = spent(player);
        assertTrue(bought > 0 && bought < 8);
        menu.getInputSlot().set(new ItemStack(Items.BREAD, 64));
        run(new TradeResourcePacket(POS, new ItemStack(Items.BREAD, 2), TradeMenu.SLOT_INPUT), player);
        int both = spent(player);
        assertTrue(both > bought, "the sale counts too");

        long food = town.getResourceCount("food");
        run(new TradeResourcePacket(POS, new ItemStack(Items.BREAD, 20), TradeMenu.SLOT_INPUT), player);
        run(new BuyResourcePacket(POS, "minecraft:bread", 16), player);

        assertEquals(food, town.getResourceCount("food"), "trades over the budget change nothing");
        assertEquals(62, menu.getInputSlot().getItem().getCount());
        assertEquals(both, spent(player));
        assertTrue(player.messages.get(player.messages.size() - 1).contains("budget"));

        level.gameTime += TradeBudgetLedger.TICKS_PER_DAY;
        assertEquals(0, spent(player));
    }

    @Test
    void aTownWithNoEmeraldsToSpeakOfTakesNoTrade() {
        town.addResource("food", 10);
        BareWorld.BarePlayer player = trader(64);

        run(new BuyResourcePacket(POS, "minecraft:bread", 1), player);

        assertEquals(10, town.getResourceCount("food"));
        assertEquals(64, player.getInventory().countItem(Items.EMERALD));
    }

    @Test
    void aSaleThatWouldPayNothingTakesNothing() {
        BareWorld.BarePlayer player = trader(0); // the town has no money
        TradeMenu menu = (TradeMenu) player.containerMenu;
        menu.getInputSlot().set(new ItemStack(Items.BREAD, 5));

        run(new TradeResourcePacket(POS, new ItemStack(Items.BREAD, 5), TradeMenu.SLOT_INPUT), player);

        assertEquals(5, menu.getInputSlot().getItem().getCount());
        assertEquals(0, town.getResourceCount("food"));
        assertEquals(0, spent(player));
    }

    @Test
    void sellingStacksOfSticksEarnsAndTakesNothing() {
        town.addResource("money", 5000);
        BareWorld.BarePlayer player = trader(0);
        TradeMenu menu = (TradeMenu) player.containerMenu;

        for (int trade = 0; trade < 20; trade++) {
            menu.getInputSlot().set(new ItemStack(Items.STICK, 64));
            run(new TradeResourcePacket(POS, new ItemStack(Items.STICK, 64), TradeMenu.SLOT_INPUT), player);
            assertEquals(64, menu.getInputSlot().getItem().getCount(), "off the market: nothing is taken");
        }

        assertEquals(5000, town.getResourceCount("money"));
        assertEquals(0, town.getResourceCount("minecraft:stick"));
        assertTrue(menu.getSlot(1).getItem().isEmpty());
        assertEquals(0, player.getInventory().countItem(Items.EMERALD));
        assertEquals("Not traded on the market.", player.messages.get(0));
    }

    @Test
    void anItemOffTheMarketCannotBeBoughtEvenFromStock() {
        town.addResource("minecraft:stick", 64);
        BareWorld.BarePlayer player = trader(64);

        run(new BuyResourcePacket(POS, "minecraft:stick", 16), player);

        assertEquals(64, town.getResourceCount("minecraft:stick"));
        assertEquals(64, player.getInventory().countItem(Items.EMERALD));
        assertEquals(List.of("Not traded on the market."), player.messages);
    }

    @Test
    void theUpdateTagCarriesOnlyWhatTheClientReads() {
        town.addResource("food", 7);
        town.recordVisit(UUID.randomUUID(), 2, new BlockPos(100, 64, 100));

        CompoundTag tag = entity.getUpdateTag();

        assertEquals(Set.of("TownId", "name", "clientResources", "clientWantedResources",
                "clientEscrowedResources", "platforms"), tag.getAllKeys(), "no visit history or storage copies");
        assertTrue(tag.getCompound("clientResources").getLong("minecraft:bread") >= 7);
    }

    @Test
    void theUpdateTagBringsTheTownsPlatformsToTheClientCopyAndClearsIt(@TempDir Path clientDir) {
        UUID id = town.getPlatformManager().addInterfacePlatform(new BlockPos(6, 0, 0));
        // The double is a ServerLevel subclass, so give it empty storage; only its client flag matters here
        BareWorld.BareLevel clientLevel = BareWorld.level(
                new DimensionDataStorage(clientDir.toFile(), DataFixers.getDataFixer()));
        BareWorld.setClientSide(clientLevel);
        CountingEntity client = new CountingEntity();
        client.setLevel(clientLevel);

        client.load(entity.getUpdateTag());
        assertEquals(1, client.getPlatformCount());
        assertEquals(McCoords.coord(new BlockPos(6, 0, 0)), client.getPlatform(id).getInterfacePos());

        town.getPlatformManager().removePlatform(id);
        client.load(entity.getUpdateTag());
        assertEquals(0, client.getPlatformCount());
    }

    @Test
    void theTownCentreSaveHoldsNoPlatformsOfItsOwn() {
        town.getPlatformManager().addInterfacePlatform(new BlockPos(6, 0, 0));
        CompoundTag saved = new CompoundTag();
        entity.saveAdditional(saved);
        assertFalse(saved.contains("platforms"));
        assertEquals(1, entity.getPlatforms().size(), "read straight from the town");
    }

    @Test
    void viewModelsGoOnlyToPlayersViewingTheTown() {
        java.util.List<Object> recipients = new java.util.ArrayList<>();
        java.util.List<Class<?>> sent = new java.util.ArrayList<>();
        PlatformAccess.networkMessages = (NetworkMessages) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { NetworkMessages.class }, (proxy, method, args) -> {
                    if (method.getName().equals("sendToPlayer")) {
                        sent.add(args[0].getClass());
                        recipients.add(args[1]);
                    }
                    return null;
                });
        BareWorld.BarePlayer viewer = player();
        BareWorld.BarePlayer bystander = player(); // stands at the Town Centre with no town screen open
        BareWorld.setField(net.minecraft.world.entity.Entity.class, bystander, "uuid", UUID.randomUUID());
        BareWorld.setField(Player.class, viewer, "containerMenu", new TradeMenu(1, viewer.getInventory(), POS));
        level.players.add(viewer);
        level.players.add(bystander);

        level.gameTime = 1;
        entity.tick(level, POS, entity.getBlockState(), entity);

        assertEquals(5, sent.size(), "a newcomer gets every view-model, trading included");
        assertTrue(recipients.stream().allMatch(to -> to == viewer));

        sent.clear();
        level.gameTime = 2;
        entity.tick(level, POS, entity.getBlockState(), entity);
        assertTrue(sent.isEmpty(), "nothing new, nothing sent");

        level.gameTime = 1 + com.quackers29.businesscraft.town.viewmodel.TownViewers.PROGRESS_REFRESH_TICKS;
        entity.tick(level, POS, entity.getBlockState(), entity);
        assertTrue(sent.contains(ProductionViewModelSyncPacket.class));
        assertTrue(sent.contains(UpgradeViewModelSyncPacket.class));
        assertTrue(recipients.stream().allMatch(to -> to == viewer));
    }

    @Test
    void anUnboundTownCentreAdoptsTheTownAtItsPosition() {
        BareWorld.setField(TownInterfaceEntity.class, entity, "townId", null);

        entity.tick(level, POS, entity.getBlockState(), entity);

        assertEquals(town.getId(), entity.getTownId());
        assertEquals(1, TownManager.get(level).getAllTowns().size());
    }

    @Test
    void anUnboundTownCentreFoundsOneTownOnItsFirstTick() {
        // A manager with no world attached, so founding has no biome to read and nobody to tell
        TownManager manager = TownManager.createHeadless();
        com.quackers29.businesscraft.testutil.RegistryFields
                .<java.util.Map<net.minecraft.server.level.ServerLevel, TownManager>>get(TownManager.class, "INSTANCES")
                .put(level, manager);
        BareWorld.setField(TownInterfaceEntity.class, entity, "townId", null);

        entity.tick(level, POS, entity.getBlockState(), entity);
        entity.tick(level, POS, entity.getBlockState(), entity);

        assertEquals(1, manager.getAllTowns().size());
        assertEquals(POS, manager.getTown(entity.getTownId()).getPosition());
    }
}
