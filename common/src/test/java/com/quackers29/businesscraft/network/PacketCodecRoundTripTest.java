package com.quackers29.businesscraft.network;

import com.quackers29.businesscraft.mc.McIds;
import java.util.ArrayList;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.RegistryHelper;
import com.quackers29.businesscraft.client.TownDebugOverlay;
import com.quackers29.businesscraft.contract.viewmodel.ContractDetailViewModel;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModel;
import com.quackers29.businesscraft.network.packets.MarketViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.ProductionViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.ResourceViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.TownInterfaceViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.TradingViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.UpgradeViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.debug.RequestTownDataPacket;
import com.quackers29.businesscraft.network.packets.debug.TownDataResponsePacket;
import com.quackers29.businesscraft.network.packets.platform.ClearPlatformLearnedRoutesPacket;
import com.quackers29.businesscraft.network.packets.platform.RefreshPlatformsPacket;
import com.quackers29.businesscraft.network.packets.platform.ResetPlatformPathPacket;
import com.quackers29.businesscraft.network.packets.platform.SetPlatformAreaPacket;
import com.quackers29.businesscraft.network.packets.platform.SetPlatformDestinationModePacket;
import com.quackers29.businesscraft.network.packets.platform.SetPlatformDestinationPacket;
import com.quackers29.businesscraft.network.packets.platform.SetPlatformEnabledPacket;
import com.quackers29.businesscraft.network.packets.platform.SetPlatformPathCreationModePacket;
import com.quackers29.businesscraft.network.packets.storage.BufferSlotStorageResponsePacket;
import com.quackers29.businesscraft.network.packets.storage.BufferStoragePacket;
import com.quackers29.businesscraft.network.packets.storage.PaymentBoardClaimPacket;
import com.quackers29.businesscraft.network.packets.storage.PaymentBoardRequestPacket;
import com.quackers29.businesscraft.network.packets.storage.PaymentBoardResponsePacket;
import com.quackers29.businesscraft.network.packets.storage.BuyResourcePacket;
import com.quackers29.businesscraft.network.packets.storage.TradeResourcePacket;
import com.quackers29.businesscraft.network.packets.town.SetTownNamePacket;
import com.quackers29.businesscraft.network.packets.ui.OpenTradeMenuPacket;
import com.quackers29.businesscraft.network.packets.ui.AcceptCourierContractPacket;
import com.quackers29.businesscraft.network.packets.ui.BidContractPacket;
import com.quackers29.businesscraft.network.packets.ui.BoundarySyncRequestPacket;
import com.quackers29.businesscraft.network.packets.ui.BoundarySyncResponsePacket;
import com.quackers29.businesscraft.network.packets.ui.ContractDetailSyncPacket;
import com.quackers29.businesscraft.network.packets.ui.ContractListSyncPacket;
import com.quackers29.businesscraft.network.packets.ui.LeaderboardDataRequestPacket;
import com.quackers29.businesscraft.network.packets.ui.LeaderboardDataResponsePacket;
import com.quackers29.businesscraft.network.packets.ui.MarketGraphCatalogPacket;
import com.quackers29.businesscraft.network.packets.ui.MarketGraphRequestPacket;
import com.quackers29.businesscraft.network.packets.ui.MarketGraphSeriesPacket;
import com.quackers29.businesscraft.network.packets.ui.OpenContractBoardPacket;
import com.quackers29.businesscraft.network.packets.ui.OpenDestinationsUIPacket;
import com.quackers29.businesscraft.network.packets.ui.OpenPaymentBoardPacket;
import com.quackers29.businesscraft.network.packets.ui.OpenTownInterfacePacket;
import com.quackers29.businesscraft.network.packets.ui.PlatformVisualizationPacket;
import com.quackers29.businesscraft.network.packets.ui.PlayerExitUIPacket;
import com.quackers29.businesscraft.network.packets.ui.RefreshDestinationsPacket;
import com.quackers29.businesscraft.network.packets.ui.RequestContractDetailPacket;
import com.quackers29.businesscraft.network.packets.ui.RequestContractListPacket;
import com.quackers29.businesscraft.network.packets.ui.RequestTownMapDataPacket;
import com.quackers29.businesscraft.network.packets.ui.RequestTownPlatformDataPacket;
import com.quackers29.businesscraft.network.packets.ui.TownMapDataResponsePacket;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket;
import com.quackers29.businesscraft.network.packets.ui.VisitHistoryRequestPacket;
import com.quackers29.businesscraft.network.packets.ui.VisitHistoryResponsePacket;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.data.ClaimStatus;
import com.quackers29.businesscraft.town.data.RewardEntry;
import com.quackers29.businesscraft.town.data.RewardSource;
import com.quackers29.businesscraft.town.data.SlotBasedStorage;
import com.quackers29.businesscraft.town.data.TownLeaderboardData;
import com.quackers29.businesscraft.town.viewmodel.MarketViewModel;
import com.quackers29.businesscraft.town.viewmodel.ProductionStatusViewModel;
import com.quackers29.businesscraft.town.viewmodel.TownInterfaceViewModel;
import com.quackers29.businesscraft.town.viewmodel.TownResourceViewModel;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import com.quackers29.businesscraft.town.viewmodel.UpgradeStatusViewModel;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exhaustive codec round-trip, uniqueness, stream-alignment, and collection-bound tests
 * for every packet declared in {@link CommonPackets#ALL}.
 */
class PacketCodecRoundTripTest {

    private static final BlockPos POS_A = new BlockPos(12, 65, -44);
    private static final BlockPos POS_B = new BlockPos(18, 65, -39);
    private static final BlockPos POS_C = new BlockPos(100, 70, 200);
    private static final UUID UUID_A = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID UUID_B = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
    private static final UUID UUID_C = UUID.fromString("99999999-8888-7777-6666-555555555555");

    private static RegistryHelper savedRegistry;

    record PacketSample<T extends BCPacket>(
            Supplier<T> factory,
            BiConsumer<T, T> verifier
    ) {
    }

    private static Map<Class<?>, PacketSample<?>> SAMPLES;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
        savedRegistry = PlatformAccess.registry;
        PlatformAccess.registry = new BuiltInRegistryHelperStub();
        SAMPLES = buildSamples();
    }

    @AfterAll
    static void restore() {
        PlatformAccess.registry = savedRegistry;
    }

    static Stream<PacketDescriptor<?>> allDescriptors() {
        return CommonPackets.ALL.stream();
    }

    @Test
    void allPacketIdsAndTypesAreUniqueAndLookupMatches() {
        assertEquals(51, CommonPackets.ALL.size(), "Expected all 51 concrete packets in CommonPackets.ALL");
        Set<ResourceLocation> ids = new HashSet<>();
        Set<Class<?>> types = new HashSet<>();

        for (PacketDescriptor<?> descriptor : CommonPackets.ALL) {
            assertNotNull(descriptor.id());
            assertEquals(CommonPackets.MOD_ID, descriptor.id().getNamespace());
            assertFalse(descriptor.id().getPath().isEmpty());
            assertTrue(ids.add(descriptor.id()), "Duplicate packet ID: " + descriptor.id());
            assertTrue(types.add(descriptor.type()), "Duplicate packet type: " + descriptor.type().getName());
            assertSame(descriptor, CommonPackets.byId(descriptor.id()));
            assertSame(descriptor, CommonPackets.byType(descriptor.type()));
        }
    }

    @Test
    void everyRegisteredPacketHasRoundTripSampleAndNoStaleSamplesExist() {
        Set<Class<?>> registeredTypes = new HashSet<>();
        for (PacketDescriptor<?> descriptor : CommonPackets.ALL) {
            registeredTypes.add(descriptor.type());
            assertTrue(SAMPLES.containsKey(descriptor.type()),
                    "Missing round-trip test sample for packet: " + descriptor.type().getName());
        }
        for (Class<?> sampleType : SAMPLES.keySet()) {
            assertTrue(registeredTypes.contains(sampleType),
                    "Stale round-trip test sample for unregistered packet: " + sampleType.getName());
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("allDescriptors")
    <T extends BCPacket> void roundTripEncodeDecodePreservesAllFields(PacketDescriptor<T> descriptor) {
        @SuppressWarnings("unchecked")
        PacketSample<T> sample = (PacketSample<T>) SAMPLES.get(descriptor.type());
        assertNotNull(sample, "No sample registered for " + descriptor.type().getName());

        T original = sample.factory().get();
        assertSame(descriptor, CommonPackets.descriptorFor(original));

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            descriptor.encoder().accept(original, buf);
            T decoded = descriptor.decoder().apply(buf);
            assertNotNull(decoded, "Decoder returned null for " + descriptor.id());
            assertEquals(0, buf.readableBytes(),
                    "Stream mismatch: " + buf.readableBytes() + " unread bytes remaining for " + descriptor.id());
            sample.verifier().accept(original, decoded);
        } finally {
            buf.release();
        }
    }

    @Test
    void marketViewModel_unknownItemDoesNotDesyncSubsequentEntries() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeInt(2);
            // Entry 1: unknown item not in registry
            buf.writeResourceLocation(new ResourceLocation("businesscraft", "nonexistent_widget"));
            new MarketViewModel.MarketPriceInfo("99.0 emeralds", 99.0f, "ghost", true).toBytes(buf);
            // Entry 2: valid item
            buf.writeResourceLocation(new ResourceLocation("minecraft", "emerald"));
            new MarketViewModel.MarketPriceInfo("1.0 emerald", 1.0f, "currency", true).toBytes(buf);
            // Summary fields after map
            buf.writeUtf("Stable");
            buf.writeInt(1);

            MarketViewModel decoded = new MarketViewModel(buf);
            assertEquals(0, buf.readableBytes());
            assertEquals(1, decoded.getItemPrices().size());
            assertNotNull(decoded.getPriceInfo(McIds.id(Items.EMERALD)));
            assertEquals(1.0f, decoded.getPriceValue(McIds.id(Items.EMERALD)), 1e-6f);
            assertEquals("Stable", decoded.getMarketStatus());
            assertEquals(1, decoded.getTotalPricedItems());
        } finally {
            buf.release();
        }
    }

    @Test
    void townResourceViewModel_unknownItemDoesNotDesyncSubsequentEntries() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeInt(2);
            // Entry 1: unknown item
            buf.writeResourceLocation(new ResourceLocation("businesscraft", "missing_crop"));
            new TownResourceViewModel.ResourceDisplayInfo(
                    "Ghost", "10", 10L, "+1/hr", "0", "100", "10%", "", "OK", false, false, List.of("Bonus")).toBytes(buf);
            // Entry 2: valid item
            buf.writeResourceLocation(new ResourceLocation("minecraft", "wheat"));
            new TownResourceViewModel.ResourceDisplayInfo(
                    "Wheat", "42", 42L, "+5/hr", "-2/hr", "200", "21%", "+3", "Surplus", false, false, List.of("Farm +1")).toBytes(buf);
            buf.writeUtf("1 resource");
            buf.writeUtf("Healthy");
            buf.writeUtf("Growing");
            buf.writeLong(15L);
            buf.writeLong(4L);
            buf.writeLong(20L);

            TownResourceViewModel decoded = new TownResourceViewModel(buf);
            assertEquals(0, buf.readableBytes());
            assertEquals(1, decoded.getResourceCount());
            assertEquals("Wheat", decoded.getResourceDisplay(McIds.id(Items.WHEAT)).getDisplayName());
            assertEquals("1 resource", decoded.getTotalResourcesDisplay());
            assertEquals(15L, decoded.getPopulation());
            assertEquals(4L, decoded.getTouristCount());
            assertEquals(20L, decoded.getMaxTourists());
        } finally {
            buf.release();
        }
    }

    @Test
    void decodeOversizedOrNegativeCollectionSizeThrowsIllegalArgumentException() {
        FriendlyByteBuf negativeBuf = new FriendlyByteBuf(Unpooled.buffer());
        negativeBuf.writeInt(-5);
        assertThrows(IllegalArgumentException.class, () -> TownMapDataResponsePacket.decode(negativeBuf));
        negativeBuf.release();

        FriendlyByteBuf hugeBuf = new FriendlyByteBuf(Unpooled.buffer());
        hugeBuf.writeInt(9);
        hugeBuf.writeZero(8);
        assertThrows(IllegalArgumentException.class, () -> BufferSlotStorageResponsePacket.decode(hugeBuf));
        hugeBuf.release();

        FriendlyByteBuf hugeDebugBuf = new FriendlyByteBuf(Unpooled.buffer());
        hugeDebugBuf.writeInt(Integer.MAX_VALUE);
        assertThrows(IllegalArgumentException.class, () -> TownDataResponsePacket.decode(hugeDebugBuf));
        hugeDebugBuf.release();
    }

    @Test
    void largeServerCollectionRoundTrips() {
        List<TownLeaderboardData> towns = new ArrayList<>();
        for (int i = 0; i < 5000; i++) {
            towns.add(new TownLeaderboardData(
                    new UUID(0L, i), "Town " + i, new BlockPos(i, 64, -i), i, i * 2L, 0.5f, i * 3L, i * 1.5, "Known"));
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        LeaderboardDataResponsePacket.encode(new LeaderboardDataResponsePacket(towns, "Town 0"), buf);
        LeaderboardDataResponsePacket decoded = LeaderboardDataResponsePacket.decode(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals(towns, decoded.getTowns());
        buf.release();
    }

    private static <T extends BCPacket> void addSample(
            Map<Class<?>, PacketSample<?>> map,
            Class<T> type,
            Supplier<T> factory,
            BiConsumer<T, T> verifier) {
        map.put(type, new PacketSample<>(factory, verifier));
    }

    static Map<Class<?>, PacketSample<?>> buildSamples() {
        Map<Class<?>, PacketSample<?>> m = new LinkedHashMap<>();

        // --- C2S ---
        addSample(m, SetTownNamePacket.class,
                () -> new SetTownNamePacket(POS_A, "Oakville"),
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getNewName(), b.getNewName());
                });

        addSample(m, SetPlatformAreaPacket.class,
                () -> new SetPlatformAreaPacket(POS_A, UUID_A, 15, 4),
                (a, b) -> {
                    assertEquals(a.getBlockPos(), b.getBlockPos());
                    assertEquals(a.getPlatformId(), b.getPlatformId());
                    assertEquals(a.getSearchRadius(), b.getSearchRadius());
                    assertEquals(a.getSpread(), b.getSpread());
                });

        addSample(m, SetPlatformEnabledPacket.class,
                () -> new SetPlatformEnabledPacket(POS_A, UUID_A, true),
                (a, b) -> {
                    assertEquals(a.getBlockPos(), b.getBlockPos());
                    assertEquals(a.getPlatformId(), b.getPlatformId());
                    assertEquals(a.isEnabled(), b.isEnabled());
                });

        addSample(m, ResetPlatformPathPacket.class,
                () -> new ResetPlatformPathPacket(POS_A, UUID_A),
                (a, b) -> {
                    assertEquals(a.getTownInterfacePos(), b.getTownInterfacePos());
                    assertEquals(a.getPlatformId(), b.getPlatformId());
                });

        addSample(m, SetPlatformPathCreationModePacket.class,
                () -> new SetPlatformPathCreationModePacket(POS_A, UUID_A, true),
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getPlatformId(), b.getPlatformId());
                    assertEquals(a.getMode(), b.getMode());
                });

        addSample(m, SetPlatformDestinationPacket.class,
                () -> new SetPlatformDestinationPacket(POS_A, UUID_A, UUID_B, true),
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getPlatformId(), b.getPlatformId());
                    assertEquals(a.getTownId(), b.getTownId());
                    assertEquals(a.isEnabled(), b.isEnabled());
                });

        addSample(m, SetPlatformDestinationModePacket.class,
                () -> new SetPlatformDestinationModePacket(POS_A, UUID_A, DestinationMode.SPECIFIC),
                (a, b) -> {
                    assertEquals(a.getTownCentrePos(), b.getTownCentrePos());
                    assertEquals(a.getPlatformId(), b.getPlatformId());
                    assertEquals(a.getMode(), b.getMode());
                });

        addSample(m, ClearPlatformLearnedRoutesPacket.class,
                () -> new ClearPlatformLearnedRoutesPacket(POS_A, UUID_A),
                (a, b) -> {
                    assertEquals(a.getTownCentrePos(), b.getTownCentrePos());
                    assertEquals(a.getPlatformId(), b.getPlatformId());
                });

        addSample(m, OpenDestinationsUIPacket.class,
                () -> new OpenDestinationsUIPacket(POS_A, UUID_A),
                (a, b) -> {
                    assertEquals(a.getBlockPos(), b.getBlockPos());
                    assertEquals(a.getPlatformId(), b.getPlatformId());
                });

        addSample(m, PlayerExitUIPacket.class,
                () -> new PlayerExitUIPacket(POS_A),
                (a, b) -> assertEquals(a.getPos(), b.getPos()));

        addSample(m, BoundarySyncRequestPacket.class,
                () -> new BoundarySyncRequestPacket(POS_A),
                (a, b) -> assertEquals(a.getPos(), b.getPos()));

        addSample(m, RequestTownPlatformDataPacket.class,
                () -> new RequestTownPlatformDataPacket(UUID_A),
                (a, b) -> assertEquals(a.getTownId(), b.getTownId()));

        addSample(m, RequestTownMapDataPacket.class,
                RequestTownMapDataPacket::new,
                (a, b) -> assertNotNull(b));

        addSample(m, TradeResourcePacket.class,
                () -> new TradeResourcePacket(POS_A, new ItemStack(Items.WHEAT, 16), 0),
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getSlotId(), b.getSlotId());
                    assertTrue(ItemStack.isSameItemSameTags(a.getItemToTrade(), b.getItemToTrade()));
                    assertEquals(a.getItemToTrade().getCount(), b.getItemToTrade().getCount());
                });

        addSample(m, PaymentBoardRequestPacket.class,
                () -> new PaymentBoardRequestPacket(POS_A),
                (a, b) -> assertEquals(a.getTownBlockPos(), b.getTownBlockPos()));

        addSample(m, PaymentBoardClaimPacket.class,
                () -> new PaymentBoardClaimPacket(POS_A, UUID_A, true),
                (a, b) -> {
                    assertEquals(a.getTownBlockPos(), b.getTownBlockPos());
                    assertEquals(a.getRewardId(), b.getRewardId());
                    assertEquals(a.isToBuffer(), b.isToBuffer());
                });

        addSample(m, BufferStoragePacket.class,
                () -> new BufferStoragePacket(POS_A, new ItemStack(Items.EMERALD, 10), 1, false),
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getSlotId(), b.getSlotId());
                    assertEquals(a.isAddOperation(), b.isAddOperation());
                    assertTrue(ItemStack.isSameItemSameTags(a.getItemStack(), b.getItemStack()));
                    assertEquals(a.getItemStack().getCount(), b.getItemStack().getCount());
                });

        addSample(m, RequestTownDataPacket.class,
                RequestTownDataPacket::new,
                (a, b) -> assertNotNull(b));

        addSample(m, OpenPaymentBoardPacket.class,
                () -> new OpenPaymentBoardPacket(POS_A),
                (a, b) -> assertEquals(a.getPos(), b.getPos()));

        addSample(m, BuyResourcePacket.class,
                () -> new BuyResourcePacket(POS_A, "minecraft:wheat", 16),
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getItemId(), b.getItemId());
                    assertEquals(a.getCount(), b.getCount());
                });

        addSample(m, OpenTradeMenuPacket.class,
                () -> new OpenTradeMenuPacket(POS_A),
                (a, b) -> assertEquals(a.getPos(), b.getPos()));

        addSample(m, OpenContractBoardPacket.class,
                () -> new OpenContractBoardPacket(POS_A),
                (a, b) -> assertEquals(a.getBlockPos(), b.getBlockPos()));

        addSample(m, OpenTownInterfacePacket.class,
                () -> new OpenTownInterfacePacket(POS_A),
                (a, b) -> assertEquals(a.getBlockPos(), b.getBlockPos()));

        addSample(m, BidContractPacket.class,
                () -> new BidContractPacket(UUID_A, 125.5f),
                (a, b) -> {
                    assertEquals(a.getContractId(), b.getContractId());
                    assertEquals(a.getAmount(), b.getAmount(), 1e-6f);
                });

        addSample(m, AcceptCourierContractPacket.class,
                () -> new AcceptCourierContractPacket(UUID_A),
                (a, b) -> assertEquals(a.getContractId(), b.getContractId()));

        addSample(m, RequestContractListPacket.class,
                () -> new RequestContractListPacket("history", 2, 20, true),
                (a, b) -> {
                    assertEquals(a.getTab(), b.getTab());
                    assertEquals(a.getPage(), b.getPage());
                    assertEquals(a.getPageSize(), b.getPageSize());
                    assertEquals(a.isShowAll(), b.isShowAll());
                });

        addSample(m, RequestContractDetailPacket.class,
                () -> new RequestContractDetailPacket(UUID_A),
                (a, b) -> assertEquals(a.getContractId(), b.getContractId()));

        addSample(m, LeaderboardDataRequestPacket.class,
                () -> new LeaderboardDataRequestPacket("Riverside"),
                (a, b) -> assertEquals(a.getCurrentTownName(), b.getCurrentTownName()));

        addSample(m, VisitHistoryRequestPacket.class,
                () -> new VisitHistoryRequestPacket(POS_A),
                (a, b) -> assertEquals(a.getPos(), b.getPos()));

        addSample(m, MarketGraphRequestPacket.class,
                () -> MarketGraphRequestPacket.select(POS_A, "wood"),
                (a, b) -> {
                    assertEquals(a.getTownPos(), b.getTownPos());
                    assertEquals(a.getAction(), b.getAction());
                    assertEquals(a.getResourceId(), b.getResourceId());
                });

        // --- S2C ---
        addSample(m, RefreshPlatformsPacket.class,
                () -> new RefreshPlatformsPacket(POS_A),
                (a, b) -> assertEquals(a.getPos(), b.getPos()));

        addSample(m, RefreshDestinationsPacket.class,
                () -> {
                    RefreshDestinationsPacket pkt = new RefreshDestinationsPacket(POS_A, UUID_A);
                    pkt.setDestinationMode(DestinationMode.AUTO);
                    pkt.addTown(UUID_B, "Hillcrest", true, 420, "NE");
                    pkt.addLearnedRoute(UUID_B, "Hillcrest", 0.75f);
                    com.quackers29.businesscraft.platform.Platform platform =
                            new com.quackers29.businesscraft.platform.Platform(UUID_A);
                    platform.setEnabled(false);
                    pkt.setSnapshot(platform, "Oakville");
                    return pkt;
                },
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getPlatformId(), b.getPlatformId());
                    assertEquals(a.getDestinationMode(), b.getDestinationMode());
                    assertEquals(a.getTownNames(), b.getTownNames());
                    assertEquals(a.getEnabledState(), b.getEnabledState());
                    assertEquals(a.getTownDistances(), b.getTownDistances());
                    assertEquals(a.getTownDirections(), b.getTownDirections());
                    assertEquals(a.getLearnedRoutes(), b.getLearnedRoutes());
                    assertEquals(a.getPlatformTag(), b.getPlatformTag());
                    assertEquals(a.getTownName(), b.getTownName());
                });

        addSample(m, PlatformVisualizationPacket.class,
                () -> new PlatformVisualizationPacket(POS_A, UUID_A),
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getPlatformId(), b.getPlatformId());
                });

        addSample(m, BoundarySyncResponsePacket.class,
                () -> new BoundarySyncResponsePacket(POS_A, 32),
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getBoundaryRadius(), b.getBoundaryRadius());
                });

        addSample(m, TownMapDataResponsePacket.class,
                () -> {
                    TownMapDataResponsePacket pkt = new TownMapDataResponsePacket();
                    pkt.addTown(UUID_A, "Oakville", POS_A, 12, 4);
                    pkt.addTown(UUID_B, "Riverside", POS_C, 25, 9);
                    return pkt;
                },
                (a, b) -> {
                    assertEquals(a.getTownData().size(), b.getTownData().size());
                    for (UUID id : a.getTownData().keySet()) {
                        var ta = a.getTownData().get(id);
                        var tb = b.getTownData().get(id);
                        assertNotNull(tb);
                        assertEquals(ta.id, tb.id);
                        assertEquals(ta.name, tb.name);
                        assertEquals(ta.position, tb.position);
                        assertEquals(ta.population, tb.population);
                        assertEquals(ta.touristCount, tb.touristCount);
                    }
                });

        addSample(m, TownPlatformDataResponsePacket.class,
                () -> {
                    TownPlatformDataResponsePacket pkt = new TownPlatformDataResponsePacket(UUID_A);
                    pkt.setTownInfo("Oakville", 18, 5, 24);
                    pkt.addPlatform(UUID_B, "North Platform", true, POS_A, POS_B, Set.of(UUID_C), 12, 3, POS_C,
                            com.quackers29.businesscraft.platform.DestinationMode.ANY);
                    return pkt;
                },
                (a, b) -> {
                    assertEquals(a.getTownId(), b.getTownId());
                    assertEquals(a.getTownInfo().name, b.getTownInfo().name);
                    assertEquals(a.getTownInfo().population, b.getTownInfo().population);
                    assertEquals(a.getTownInfo().touristCount, b.getTownInfo().touristCount);
                    assertEquals(a.getTownInfo().boundaryRadius, b.getTownInfo().boundaryRadius);
                    assertEquals(1, b.getPlatforms().size());
                    var pa = a.getPlatforms().get(UUID_B);
                    var pb = b.getPlatforms().get(UUID_B);
                    assertEquals(pa.name, pb.name);
                    assertEquals(pa.enabled, pb.enabled);
                    assertEquals(pa.startPos, pb.startPos);
                    assertEquals(pa.endPos, pb.endPos);
                    assertEquals(pa.enabledDestinations, pb.enabledDestinations);
                    assertEquals(pa.destinationMode, pb.destinationMode);
                    assertEquals(pa.searchRadius, pb.searchRadius);
                    assertEquals(pa.spread, pb.spread);
                    assertEquals(pa.interfacePos, pb.interfacePos);
                });

        addSample(m, PaymentBoardResponsePacket.class,
                () -> {
                    RewardEntry entry = RewardEntry.fromNetworkWithMetadata(
                            UUID_A, 1000L, 9000L,
                            RewardSource.TOURIST_PAYMENT,
                            List.of(new ItemStack(Items.EMERALD, 7)),
                            ClaimStatus.UNCLAIMED,
                            "ALL",
                            Map.of("origin", "Riverside"));
                    return new PaymentBoardResponsePacket(List.of(entry));
                },
                (a, b) -> {
                    assertEquals(1, b.getRewards().size());
                    RewardEntry ra = a.getRewards().get(0);
                    RewardEntry rb = b.getRewards().get(0);
                    assertEquals(ra.getId(), rb.getId());
                    assertEquals(ra.getTimestamp(), rb.getTimestamp());
                    assertEquals(ra.getExpirationTime(), rb.getExpirationTime());
                    assertEquals(ra.getSource(), rb.getSource());
                    assertEquals(ra.getStatus(), rb.getStatus());
                    assertEquals(ra.getEligibility(), rb.getEligibility());
                    assertEquals(ra.getMetadata(), rb.getMetadata());
                    assertEquals(1, rb.getRewards().size());
                    assertTrue(ItemStack.isSameItemSameTags(ra.getRewards().get(0), rb.getRewards().get(0)));
                    assertEquals(ra.getRewards().get(0).getCount(), rb.getRewards().get(0).getCount());
                });

        addSample(m, BufferSlotStorageResponsePacket.class,
                () -> {
                    SlotBasedStorage slots = new SlotBasedStorage(18);
                    slots.setSlot(0, new ItemStack(Items.EMERALD, 12));
                    slots.setSlot(5, new ItemStack(Items.BREAD, 4));
                    return new BufferSlotStorageResponsePacket(slots);
                },
                (a, b) -> {
                    assertEquals(a.getSlotStorage().getSlotCount(), b.getSlotStorage().getSlotCount());
                    for (int i = 0; i < a.getSlotStorage().getSlotCount(); i++) {
                        ItemStack sa = a.getSlotStorage().getSlot(i);
                        ItemStack sb = b.getSlotStorage().getSlot(i);
                        assertEquals(sa.isEmpty(), sb.isEmpty());
                        if (!sa.isEmpty()) {
                            assertTrue(ItemStack.isSameItemSameTags(sa, sb));
                            assertEquals(sa.getCount(), sb.getCount());
                        }
                    }
                });

        addSample(m, TownDataResponsePacket.class,
                () -> new TownDataResponsePacket(List.of(
                        new TownDebugOverlay.TownDebugData(
                                UUID_A.toString(), "Oakville", "12, 65, -44", 10,
                                true, true, 33))),
                (a, b) -> {
                    assertEquals(1, b.getTownData().size());
                    var da = a.getTownData().get(0);
                    var db = b.getTownData().get(0);
                    assertEquals(da.id, db.id);
                    assertEquals(da.name, db.name);
                    assertEquals(da.position, db.position);
                    assertEquals(da.population, db.population);
                    assertEquals(da.touristSpawningEnabled, db.touristSpawningEnabled);
                    assertEquals(da.canSpawnTourists, db.canSpawnTourists);
                    assertEquals(da.totalVisitors, db.totalVisitors);
                });

        addSample(m, ResourceViewModelSyncPacket.class,
                () -> {
                    var info = new TownResourceViewModel.ResourceDisplayInfo(
                            "Wheat", "1.2K", 1234L, "+6/hr", "-2/hr", "500", "24%", "+10", "Surplus",
                            false, false, List.of("Granary +50"));
                    var vm = new TownResourceViewModel(
                            Map.of(McIds.id(Items.WHEAT), info), "1 resource", "Healthy", "Growing", 14L, 5L, 20L);
                    return new ResourceViewModelSyncPacket(POS_A, vm);
                },
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    var va = a.getViewModel();
                    var vb = b.getViewModel();
                    assertEquals(va.getTotalResourcesDisplay(), vb.getTotalResourcesDisplay());
                    assertEquals(va.getOverallStatus(), vb.getOverallStatus());
                    assertEquals(va.getEconomicTrend(), vb.getEconomicTrend());
                    assertEquals(va.getPopulation(), vb.getPopulation());
                    assertEquals(va.getTouristCount(), vb.getTouristCount());
                    assertEquals(va.getMaxTourists(), vb.getMaxTourists());
                    var ia = va.getResourceDisplay(McIds.id(Items.WHEAT));
                    var ib = vb.getResourceDisplay(McIds.id(Items.WHEAT));
                    assertNotNull(ib);
                    assertEquals(ia.getDisplayName(), ib.getDisplayName());
                    assertEquals(ia.getCurrentAmount(), ib.getCurrentAmount());
                    assertEquals(ia.getAmount(), ib.getAmount());
                    assertEquals(ia.getActiveEffects(), ib.getActiveEffects());
                });

        addSample(m, ProductionViewModelSyncPacket.class,
                () -> {
                    var recipe = new ProductionStatusViewModel.ProductionRecipeInfo(
                            "farming", "Farming", "Active", "50%", "50% Complete", "2 min",
                            "None", "Food: 5", "+2.5 Food/min", true, true, 0.5f);
                    var vm = new ProductionStatusViewModel(Map.of("farming", recipe), false);
                    return new ProductionViewModelSyncPacket(POS_A, vm);
                },
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    var va = a.getViewModel();
                    var vb = b.getViewModel();
                    assertEquals(va.isProductionEnabled(), vb.isProductionEnabled());
                    var ra = va.getRecipeInfo("farming");
                    var rb = vb.getRecipeInfo("farming");
                    assertNotNull(rb);
                    assertEquals(ra.getDisplayName(), rb.getDisplayName());
                    assertEquals(ra.getListText(), rb.getListText());
                    assertEquals(ra.getProductionRateText(), rb.getProductionRateText());
                    assertEquals(ra.getProgressPercentage(), rb.getProgressPercentage(), 1e-6f);
                });

        addSample(m, UpgradeViewModelSyncPacket.class,
                () -> {
                    var node = new UpgradeStatusViewModel.UpgradeDisplayInfo(
                            "basic_settlement", "Basic Settlement", "core", "Founding tier",
                            1, 1, false, true, true, false, false,
                            "Unlocked", "Done", "0m", "0m", "None", "None", "+10 cap", List.of("+5 cap", "+10 cap"),
                            "None", 1.0f, 1.0f);
                    var vm = new UpgradeStatusViewModel(
                            Map.of("basic_settlement", node),
                            List.of("basic_settlement"), List.of("farming"), List.of("advanced"),
                            "1 unlocked", "Idle", "100%", "Base: 100%", 1.0f, false);
                    return new UpgradeViewModelSyncPacket(POS_A, vm);
                },
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    var va = a.getViewModel();
                    var vb = b.getViewModel();
                    assertEquals(va.getUnlockedUpgradeIds(), vb.getUnlockedUpgradeIds());
                    assertEquals(va.getResearchableUpgradeIds(), vb.getResearchableUpgradeIds());
                    assertEquals(va.getLockedUpgradeIds(), vb.getLockedUpgradeIds());
                    assertEquals(va.getResearchSpeedMultiplier(), vb.getResearchSpeedMultiplier(), 1e-6f);
                    assertEquals(va.isResearchEnabled(), vb.isResearchEnabled());
                    assertEquals(va.getUpgradeInfo("basic_settlement").getDisplayName(),
                            vb.getUpgradeInfo("basic_settlement").getDisplayName());
                    assertEquals("+5 cap", vb.getUpgradeInfo("basic_settlement").getEffectsText(1));
                });

        addSample(m, MarketViewModelSyncPacket.class,
                () -> {
                    var price = new MarketViewModel.MarketPriceInfo("2.5 emeralds", 2.5f, "food", true);
                    var vm = new MarketViewModel(Map.of(McIds.id(Items.WHEAT), price), "Active", 1);
                    return new MarketViewModelSyncPacket(vm);
                },
                (a, b) -> {
                    var va = a.getMarketViewModel();
                    var vb = b.getMarketViewModel();
                    assertEquals(va.getMarketStatus(), vb.getMarketStatus());
                    assertEquals(va.getTotalPricedItems(), vb.getTotalPricedItems());
                    assertEquals(va.getPriceValue(McIds.id(Items.WHEAT)), vb.getPriceValue(McIds.id(Items.WHEAT)), 1e-6f);
                });

        addSample(m, TownInterfaceViewModelSyncPacket.class,
                () -> {
                    var vm = new TownInterfaceViewModel(
                            "Oakville", "Plains", "Balanced Hamlet",
                            "10/20", "3/6", "85%", "4/10",
                            new TownInterfaceViewModel.Figures(10, 20, 3, 6, 84.6f, 4, 10),
                            TownInterfaceViewModel.Status.NORMAL,
                            TownInterfaceViewModel.Status.NORMAL,
                            TownInterfaceViewModel.Status.WARNING,
                            true, false, 42, 12345.5, 18.0f, "Known · 12.3km",
                            "", "3 waiting", "2 recent");
                    return new TownInterfaceViewModelSyncPacket(POS_A, vm);
                },
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    var va = a.getViewModel();
                    var vb = b.getViewModel();
                    assertEquals(va.getTownName(), vb.getTownName());
                    assertEquals(va.getBiomeFormatted(), vb.getBiomeFormatted());
                    assertEquals(va.getPopulationDisplay(), vb.getPopulationDisplay());
                    assertEquals(va.getWorkUnitsStatus(), vb.getWorkUnitsStatus());
                    assertEquals(va.getFigures(), vb.getFigures());
                    assertEquals(va.getNotorietyDisplay(), vb.getNotorietyDisplay());
                    assertEquals(va.isSpawningEnabled(), vb.isSpawningEnabled());
                    assertEquals(va.getTotalTouristsArrived(), vb.getTotalTouristsArrived());
                    assertEquals(va.getTotalTouristDistance(), vb.getTotalTouristDistance(), 1e-6);
                    assertEquals(va.getBorderRadius(), vb.getBorderRadius(), 1e-6f);
                });

        addSample(m, TradingViewModelSyncPacket.class,
                () -> {
                    var info = new TradingViewModel.TradingResourceInfo(
                            "food", "Food", "100/500", 100f, 500f, 1.5f, "1.5E",
                            true, true, "Available", "Click to trade");
                    var quote = new TradingViewModel.ItemQuote("food",
                            new com.quackers29.businesscraft.economy.MarketQuote(0.2, -0.1, 100, 500, 300, 400, 1),
                            "0.18", "0.24");
                    var vm = new TradingViewModel(Map.of("food", info),
                            Map.of("minecraft:bread", quote),
                            "Emeralds", "Just now",
                            new TradingViewModel.Desk("Oakville", "minecraft:emerald", 40,
                                    List.of(new TradingViewModel.BuyOffer("minecraft:bread", "Bread", quote, 100))),
                            TradingViewModel.Budget.of(48, 11, "Emerald"),
                            new com.quackers29.businesscraft.economy.TradeSpread(1.3, 0.7));
                    return new TradingViewModelSyncPacket(vm);
                },
                (a, b) -> {
                    var va = a.getViewModel();
                    var vb = b.getViewModel();
                    assertEquals(va.getCurrencyName(), vb.getCurrencyName());
                    assertEquals(va.getLastUpdatedText(), vb.getLastUpdatedText());
                    assertEquals(va.getResourceInfo(), vb.getResourceInfo());
                    assertEquals(va.getItemQuotes(), vb.getItemQuotes());
                    assertEquals(va.getDesk(), vb.getDesk());
                    assertEquals(va.getBudget(), vb.getBudget());
                    assertEquals(va.getSpread(), vb.getSpread());
                });

        addSample(m, ContractListSyncPacket.class,
                () -> {
                    var summary = new ContractSummaryViewModel(
                            UUID_A, "sell", "food", "minecraft:bread", 50L, UUID_B, "Oakville",
                            "2m", "80E", "Open", "1.6E", 80f, true, false, false, false);
                    return new ContractListSyncPacket(
                            "auction", List.of(summary), 0, 20, 1, false, 123456L);
                },
                (a, b) -> {
                    assertEquals(a.getTab(), b.getTab());
                    assertEquals(a.getPage(), b.getPage());
                    assertEquals(a.getPageSize(), b.getPageSize());
                    assertEquals(a.getTotalCount(), b.getTotalCount());
                    assertEquals(a.hasMore(), b.hasMore());
                    assertEquals(a.getServerCurrentTime(), b.getServerCurrentTime());
                    assertEquals(1, b.getContracts().size());
                    assertEquals(a.getContracts().get(0).getContractId(), b.getContracts().get(0).getContractId());
                    assertEquals(80f, b.getContracts().get(0).getHighestBid());
                    assertEquals("minecraft:bread", b.getContracts().get(0).getIconItemId());
                });

        addSample(m, ContractDetailSyncPacket.class,
                () -> {
                    var detail = new ContractDetailViewModel(
                            UUID_A, "sell", "food", 50, UUID_B, "Oakville",
                            "2m", "80E", "Open", "1.6E", "Today", "Tomorrow",
                            null, "CourierBob", "Riverside", "Tooltip",
                            "Riverside", "10E", "80E", 80f, 12L,
                            true, false, false, false, false,
                            List.of(new ContractDetailViewModel.BidDisplayInfo("Riverside", "80E", true)));
                    return new ContractDetailSyncPacket(detail, 987654L);
                },
                (a, b) -> {
                    assertEquals(a.getServerCurrentTime(), b.getServerCurrentTime());
                    assertEquals(a.getDetail().getContractId(), b.getDetail().getContractId());
                    assertEquals(80f, b.getDetail().getHighestBid());
                    assertEquals(12L, b.getDetail().getDeliveredAmount());
                    assertEquals(a.getDetail().getDeliveryProgressDisplay(), b.getDetail().getDeliveryProgressDisplay());
                    assertEquals(a.getDetail().getCourierName(), b.getDetail().getCourierName());
                    assertEquals(a.getDetail().getBids(), b.getDetail().getBids());
                });

        addSample(m, LeaderboardDataResponsePacket.class,
                () -> new LeaderboardDataResponsePacket(
                        List.of(new TownLeaderboardData(
                                UUID_A, "Oakville", POS_A, 15L, 250L, 0.9f, 40L, 12000.0, "Station")),
                        "Oakville"),
                (a, b) -> {
                    assertEquals(a.getCurrentTownName(), b.getCurrentTownName());
                    assertEquals(a.getTowns(), b.getTowns());
                });

        addSample(m, VisitHistoryResponsePacket.class,
                () -> new VisitHistoryResponsePacket(
                        POS_A,
                        List.of(new VisitHistoryResponsePacket.Entry(5000L, UUID_B, "Riverside", 3, POS_C))),
                (a, b) -> {
                    assertEquals(a.getBlockPos(), b.getBlockPos());
                    assertEquals(a.getEntries(), b.getEntries());
                });

        addSample(m, MarketGraphCatalogPacket.class,
                () -> new MarketGraphCatalogPacket(
                        POS_A, "Oakville", "Emerald", 48000L,
                        List.of(new MarketGraphCatalogPacket.ItemSummary(
                                "wood", "minecraft:oak_log", "Oak Log", 0.25f, 0.28f))),
                (a, b) -> {
                    assertEquals(a.getTownPos(), b.getTownPos());
                    assertEquals(a.getTownName(), b.getTownName());
                    assertEquals(a.getCurrencyName(), b.getCurrencyName());
                    assertEquals(a.getCurrentGameTick(), b.getCurrentGameTick());
                    assertEquals(a.getItems(), b.getItems());
                });

        addSample(m, MarketGraphSeriesPacket.class,
                () -> new MarketGraphSeriesPacket(
                        POS_A, "wood", 48000L, false, 0.27f, 0.30f,
                        new long[] { 46000L, 47000L, 48000L },
                        new float[] { 0.25f, 0.26f, 0.27f },
                        new long[] { 47000L, 48000L },
                        new float[] { 0.29f, 0.30f },
                        List.of(new MarketGraphSeriesPacket.OtherTownSeries(
                                UUID_B, "Pinehaven", 0.24f,
                                new long[] { 47000L, 48000L },
                                new float[] { 0.23f, 0.24f }))),
                (a, b) -> {
                    assertEquals(a.getTownPos(), b.getTownPos());
                    assertEquals(a.getResourceId(), b.getResourceId());
                    assertEquals(a.getCurrentGameTick(), b.getCurrentGameTick());
                    assertEquals(a.isAppend(), b.isAppend());
                    assertEquals(a.getCurrentGlobalPrice(), b.getCurrentGlobalPrice(), 0.0f);
                    assertEquals(a.getCurrentTownPrice(), b.getCurrentTownPrice(), 0.0f);
                    assertArrayEquals(a.getGlobalTicks(), b.getGlobalTicks());
                    assertArrayEquals(a.getGlobalPrices(), b.getGlobalPrices(), 0.0f);
                    assertArrayEquals(a.getTownTicks(), b.getTownTicks());
                    assertArrayEquals(a.getTownPrices(), b.getTownPrices(), 0.0f);
                    assertEquals(a.getOtherTowns().size(), b.getOtherTowns().size());
                    for (int i = 0; i < a.getOtherTowns().size(); i++) {
                        MarketGraphSeriesPacket.OtherTownSeries oa = a.getOtherTowns().get(i);
                        MarketGraphSeriesPacket.OtherTownSeries ob = b.getOtherTowns().get(i);
                        assertEquals(oa.townId(), ob.townId());
                        assertEquals(oa.townName(), ob.townName());
                        assertEquals(oa.currentPrice(), ob.currentPrice(), 0.0f);
                        assertArrayEquals(oa.ticks(), ob.ticks());
                        assertArrayEquals(oa.prices(), ob.prices(), 0.0f);
                    }
                });

        return m;
    }

    private static class BuiltInRegistryHelperStub implements RegistryHelper {
        @Override public <T extends Block> Supplier<T> registerBlock(String name, Supplier<T> block) { return block; }
        @Override public <T extends Item> Supplier<T> registerBlockItem(String name, Supplier<? extends Block> block) { return () -> null; }
        @Override public <T extends EntityType<?>> Supplier<T> registerEntityType(String name, Supplier<T> entityType) { return entityType; }
        @Override public <T extends BlockEntityType<?>> Supplier<T> registerBlockEntityType(String name, Supplier<T> blockEntityType) { return blockEntityType; }
        @Override public <T extends MenuType<?>> Supplier<T> registerMenuType(String name, Supplier<T> menuType) { return menuType; }
        @Override public <T extends AbstractContainerMenu> Supplier<MenuType<T>> registerExtendedMenuType(String name, MenuFactory<T> factory) { return () -> null; }

        @Override
        public @Nullable Item getItem(@Nullable ResourceLocation location) {
            return RegistryHelper.lookupBuiltInItem(location);
        }

        @Override
        public ResourceLocation getItemKey(Item item) {
            return BuiltInRegistries.ITEM.getKey(item);
        }

        @Override
        public Iterable<Item> getItems() {
            return BuiltInRegistries.ITEM;
        }
    }
}
