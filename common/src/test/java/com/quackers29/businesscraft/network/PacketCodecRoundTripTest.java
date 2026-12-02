package com.quackers29.businesscraft.network;

import java.util.ArrayList;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.RegistryHelper;
import com.quackers29.businesscraft.client.TownDebugOverlay;
import com.quackers29.businesscraft.contract.Contract;
import com.quackers29.businesscraft.contract.SellContract;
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
import com.quackers29.businesscraft.network.packets.platform.SetPlatformPathPacket;
import com.quackers29.businesscraft.network.packets.storage.BufferSlotStorageResponsePacket;
import com.quackers29.businesscraft.network.packets.storage.BufferStoragePacket;
import com.quackers29.businesscraft.network.packets.storage.BufferStorageResponsePacket;
import com.quackers29.businesscraft.network.packets.storage.CommunalStoragePacket;
import com.quackers29.businesscraft.network.packets.storage.CommunalStorageResponsePacket;
import com.quackers29.businesscraft.network.packets.storage.PaymentBoardClaimPacket;
import com.quackers29.businesscraft.network.packets.storage.PaymentBoardRequestPacket;
import com.quackers29.businesscraft.network.packets.storage.PaymentBoardResponsePacket;
import com.quackers29.businesscraft.network.packets.storage.PersonalStoragePacket;
import com.quackers29.businesscraft.network.packets.storage.PersonalStorageRequestPacket;
import com.quackers29.businesscraft.network.packets.storage.PersonalStorageResponsePacket;
import com.quackers29.businesscraft.network.packets.storage.TradeResourcePacket;
import com.quackers29.businesscraft.network.packets.town.SetTownNamePacket;
import com.quackers29.businesscraft.network.packets.town.ToggleTouristSpawningPacket;
import com.quackers29.businesscraft.network.packets.ui.OpenTradeMenuPacket;
import com.quackers29.businesscraft.network.packets.ui.BidContractPacket;
import com.quackers29.businesscraft.network.packets.ui.BoundarySyncRequestPacket;
import com.quackers29.businesscraft.network.packets.ui.BoundarySyncResponsePacket;
import com.quackers29.businesscraft.network.packets.ui.ContractDetailSyncPacket;
import com.quackers29.businesscraft.network.packets.ui.ContractListSyncPacket;
import com.quackers29.businesscraft.network.packets.ui.ContractSyncPacket;
import com.quackers29.businesscraft.network.packets.ui.LeaderboardDataRequestPacket;
import com.quackers29.businesscraft.network.packets.ui.LeaderboardDataResponsePacket;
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
import com.quackers29.businesscraft.network.packets.ui.TownOverviewSyncPacket;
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

    private record PacketSample<T extends BCPacket>(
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
        assertEquals(56, CommonPackets.ALL.size(), "Expected all 56 concrete packets in CommonPackets.ALL");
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
            assertNotNull(decoded.getPriceInfo(Items.EMERALD));
            assertEquals(1.0f, decoded.getPriceValue(Items.EMERALD), 1e-6f);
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
                    "Ghost", "10", "+1/hr", "0", "100", "10%", "", "OK", false, false, List.of("Bonus")).toBytes(buf);
            // Entry 2: valid item
            buf.writeResourceLocation(new ResourceLocation("minecraft", "wheat"));
            new TownResourceViewModel.ResourceDisplayInfo(
                    "Wheat", "42", "+5/hr", "-2/hr", "200", "21%", "+3", "Surplus", false, false, List.of("Farm +1")).toBytes(buf);
            buf.writeUtf("1 resource");
            buf.writeUtf("Healthy");
            buf.writeUtf("Growing");
            buf.writeLong(15L);
            buf.writeLong(4L);
            buf.writeLong(20L);

            TownResourceViewModel decoded = new TownResourceViewModel(buf);
            assertEquals(0, buf.readableBytes());
            assertEquals(1, decoded.getResourceCount());
            assertEquals("Wheat", decoded.getResourceDisplay(Items.WHEAT).getDisplayName());
            assertEquals("1 resource", decoded.getTotalResourcesDisplay());
            assertEquals(15L, decoded.getPopulation());
            assertEquals(4L, decoded.getTouristCount());
            assertEquals(20L, decoded.getMaxTourists());
        } finally {
            buf.release();
        }
    }

    @Test
    void storageResponsePackets_skipNullItemKeyWithoutDesync() {
        RegistryHelper original = PlatformAccess.registry;
        PlatformAccess.registry = new BuiltInRegistryHelperStub() {
            @Override
            public ResourceLocation getItemKey(Item item) {
                return item == Items.DIRT ? null : super.getItemKey(item);
            }
        };
        try {
            Map<Item, Long> items = new LinkedHashMap<>();
            items.put(Items.DIRT, 5L);
            items.put(Items.EMERALD, 25L);

            FriendlyByteBuf buf1 = new FriendlyByteBuf(Unpooled.buffer());
            BufferStorageResponsePacket.encode(new BufferStorageResponsePacket(items), buf1);
            BufferStorageResponsePacket dec1 = BufferStorageResponsePacket.decode(buf1);
            assertEquals(0, buf1.readableBytes());
            assertEquals(Map.of(Items.EMERALD, 25L), dec1.getBufferItems());
            buf1.release();

            FriendlyByteBuf buf2 = new FriendlyByteBuf(Unpooled.buffer());
            CommunalStorageResponsePacket.encode(new CommunalStorageResponsePacket(items), buf2);
            CommunalStorageResponsePacket dec2 = CommunalStorageResponsePacket.decode(buf2);
            assertEquals(0, buf2.readableBytes());
            assertEquals(Map.of(Items.EMERALD, 25L), dec2.getStorageItems());
            buf2.release();

            FriendlyByteBuf buf3 = new FriendlyByteBuf(Unpooled.buffer());
            PersonalStorageResponsePacket.encode(new PersonalStorageResponsePacket(items), buf3);
            PersonalStorageResponsePacket dec3 = PersonalStorageResponsePacket.decode(buf3);
            assertEquals(0, buf3.readableBytes());
            assertEquals(Map.of(Items.EMERALD, 25L), dec3.getStorageItems());
            buf3.release();
        } finally {
            PlatformAccess.registry = original;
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

    private static Map<Class<?>, PacketSample<?>> buildSamples() {
        Map<Class<?>, PacketSample<?>> m = new LinkedHashMap<>();

        // --- C2S ---
        addSample(m, ToggleTouristSpawningPacket.class,
                () -> new ToggleTouristSpawningPacket(POS_A),
                (a, b) -> assertEquals(a.getPos(), b.getPos()));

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

        addSample(m, SetPlatformPathPacket.class,
                () -> new SetPlatformPathPacket(POS_A, UUID_A, POS_B, POS_C),
                (a, b) -> {
                    assertEquals(a.getBlockPos(), b.getBlockPos());
                    assertEquals(a.getPlatformId(), b.getPlatformId());
                    assertEquals(a.getStartPos(), b.getStartPos());
                    assertEquals(a.getEndPos(), b.getEndPos());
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

        addSample(m, CommunalStoragePacket.class,
                () -> new CommunalStoragePacket(POS_A, new ItemStack(Items.OAK_PLANKS, 32), 2, true),
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getSlotId(), b.getSlotId());
                    assertEquals(a.isAddOperation(), b.isAddOperation());
                    assertTrue(ItemStack.isSameItemSameTags(a.getItemStack(), b.getItemStack()));
                    assertEquals(a.getItemStack().getCount(), b.getItemStack().getCount());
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

        addSample(m, PersonalStoragePacket.class,
                () -> new PersonalStoragePacket(POS_A, new ItemStack(Items.BREAD, 8), 3, true, UUID_A),
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getSlotId(), b.getSlotId());
                    assertEquals(a.isAddOperation(), b.isAddOperation());
                    assertEquals(a.getPlayerId(), b.getPlayerId());
                    assertTrue(ItemStack.isSameItemSameTags(a.getItemStack(), b.getItemStack()));
                    assertEquals(a.getItemStack().getCount(), b.getItemStack().getCount());
                });

        addSample(m, PersonalStorageRequestPacket.class,
                () -> new PersonalStorageRequestPacket(POS_A, UUID_A),
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    assertEquals(a.getPlayerId(), b.getPlayerId());
                });

        addSample(m, RequestTownDataPacket.class,
                RequestTownDataPacket::new,
                (a, b) -> assertNotNull(b));

        addSample(m, OpenPaymentBoardPacket.class,
                () -> new OpenPaymentBoardPacket(POS_A),
                (a, b) -> assertEquals(a.getPos(), b.getPos()));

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

        addSample(m, CommunalStorageResponsePacket.class,
                () -> new CommunalStorageResponsePacket(Map.of(Items.WHEAT, 120L, Items.EMERALD, 45L)),
                (a, b) -> assertEquals(a.getStorageItems(), b.getStorageItems()));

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

        addSample(m, BufferStorageResponsePacket.class,
                () -> new BufferStorageResponsePacket(Map.of(Items.APPLE, 3L, Items.EMERALD, 19L)),
                (a, b) -> assertEquals(a.getBufferItems(), b.getBufferItems()));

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

        addSample(m, PersonalStorageResponsePacket.class,
                () -> new PersonalStorageResponsePacket(Map.of(Items.BREAD, 14L)),
                (a, b) -> assertEquals(a.getStorageItems(), b.getStorageItems()));

        addSample(m, TownDataResponsePacket.class,
                () -> new TownDataResponsePacket(List.of(
                        new TownDebugOverlay.TownDebugData(
                                UUID_A.toString(), "Oakville", "12, 65, -44", 10,
                                true, true, "10, 65, -40", null, 33))),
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
                    assertEquals(da.pathStart, db.pathStart);
                    assertEquals(da.pathEnd, db.pathEnd);
                    assertEquals(da.totalVisitors, db.totalVisitors);
                });

        addSample(m, ResourceViewModelSyncPacket.class,
                () -> {
                    var info = new TownResourceViewModel.ResourceDisplayInfo(
                            "Wheat", "120", "+6/hr", "-2/hr", "500", "24%", "+10", "Surplus",
                            false, false, List.of("Granary +50"));
                    var vm = new TownResourceViewModel(
                            Map.of(Items.WHEAT, info), "1 resource", "Healthy", "Growing", 14L, 5L, 20L);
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
                    var ia = va.getResourceDisplay(Items.WHEAT);
                    var ib = vb.getResourceDisplay(Items.WHEAT);
                    assertNotNull(ib);
                    assertEquals(ia.getDisplayName(), ib.getDisplayName());
                    assertEquals(ia.getCurrentAmount(), ib.getCurrentAmount());
                    assertEquals(ia.getActiveEffects(), ib.getActiveEffects());
                });

        addSample(m, ProductionViewModelSyncPacket.class,
                () -> {
                    var recipe = new ProductionStatusViewModel.ProductionRecipeInfo(
                            "farming", "Farming", "Active", "50%", "1 day",
                            "None", "Food: 5", "+5/day", true, true, 0.5f);
                    var vm = new ProductionStatusViewModel(
                            Map.of("farming", recipe), "1 active", "All Running", "Normal");
                    return new ProductionViewModelSyncPacket(POS_A, vm);
                },
                (a, b) -> {
                    assertEquals(a.getPos(), b.getPos());
                    var va = a.getViewModel();
                    var vb = b.getViewModel();
                    assertEquals(va.getTotalActiveProductions(), vb.getTotalActiveProductions());
                    assertEquals(va.getOverallStatus(), vb.getOverallStatus());
                    assertEquals(va.getEconomicOutput(), vb.getEconomicOutput());
                    var ra = va.getRecipeInfo("farming");
                    var rb = vb.getRecipeInfo("farming");
                    assertNotNull(rb);
                    assertEquals(ra.getDisplayName(), rb.getDisplayName());
                    assertEquals(ra.getProgressPercentage(), rb.getProgressPercentage(), 1e-6f);
                });

        addSample(m, UpgradeViewModelSyncPacket.class,
                () -> {
                    var node = new UpgradeStatusViewModel.UpgradeDisplayInfo(
                            "basic_settlement", "Basic Settlement", "core", "Founding tier",
                            1, 1, false, true, true, false, false,
                            "Unlocked", "Done", "0m", "0m", "None", "None", "+10 cap", "None", 1.0f, 1.0f);
                    var vm = new UpgradeStatusViewModel(
                            Map.of("basic_settlement", node),
                            List.of("basic_settlement"), List.of("farming"), List.of("advanced"),
                            "1 unlocked", "Idle", "100%", "Base: 100%", 1.0f);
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
                    assertEquals(va.getUpgradeInfo("basic_settlement").getDisplayName(),
                            vb.getUpgradeInfo("basic_settlement").getDisplayName());
                });

        addSample(m, MarketViewModelSyncPacket.class,
                () -> {
                    var price = new MarketViewModel.MarketPriceInfo("2.5 emeralds", 2.5f, "food", true);
                    var vm = new MarketViewModel(Map.of(Items.WHEAT, price), "Active", 1);
                    return new MarketViewModelSyncPacket(vm);
                },
                (a, b) -> {
                    var va = a.getMarketViewModel();
                    var vb = b.getMarketViewModel();
                    assertEquals(va.getMarketStatus(), vb.getMarketStatus());
                    assertEquals(va.getTotalPricedItems(), vb.getTotalPricedItems());
                    assertEquals(va.getPriceValue(Items.WHEAT), vb.getPriceValue(Items.WHEAT), 1e-6f);
                });

        addSample(m, TownInterfaceViewModelSyncPacket.class,
                () -> {
                    var vm = new TownInterfaceViewModel(
                            "Oakville", "Plains", "Balanced Hamlet",
                            "10/20", "3/6", "85%", "4/10",
                            TownInterfaceViewModel.Status.NORMAL,
                            TownInterfaceViewModel.Status.NORMAL,
                            TownInterfaceViewModel.Status.WARNING,
                            true, false, 42, 12345.5, 18.0f,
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
                    var vm = new TradingViewModel(Map.of("food", info), "Emeralds", "Just now");
                    return new TradingViewModelSyncPacket(vm);
                },
                (a, b) -> {
                    var va = a.getViewModel();
                    var vb = b.getViewModel();
                    assertEquals(va.getCurrencyName(), vb.getCurrencyName());
                    assertEquals(va.getLastUpdatedText(), vb.getLastUpdatedText());
                    assertEquals(va.getResourceInfo(), vb.getResourceInfo());
                });

        addSample(m, ContractSyncPacket.class,
                () -> {
                    SellContract contract = new SellContract(UUID_A, "Oakville", 60_000L, "food", 40L, 1.5f);
                    return new ContractSyncPacket(List.of(contract), Map.of("food", 1.5f));
                },
                (a, b) -> {
                    assertEquals(1, b.getContracts().size());
                    Contract ca = a.getContracts().get(0);
                    Contract cb = b.getContracts().get(0);
                    assertEquals(ca.getId(), cb.getId());
                    assertEquals(ca.getIssuerTownId(), cb.getIssuerTownId());
                    assertEquals(ca.getIssuerTownName(), cb.getIssuerTownName());
                    assertEquals(a.getMarketPrices(), b.getMarketPrices());
                });

        addSample(m, ContractListSyncPacket.class,
                () -> {
                    var summary = new ContractSummaryViewModel(
                            UUID_A, "sell", "food", 50L, UUID_B, "Oakville",
                            "2m", "80E", "Open", "1.6E", true, false, false, false);
                    return new ContractListSyncPacket(
                            "auction", List.of(summary), 0, 20, 1, false, 123456L, Map.of("food", 1.6f));
                },
                (a, b) -> {
                    assertEquals(a.getTab(), b.getTab());
                    assertEquals(a.getPage(), b.getPage());
                    assertEquals(a.getPageSize(), b.getPageSize());
                    assertEquals(a.getTotalCount(), b.getTotalCount());
                    assertEquals(a.hasMore(), b.hasMore());
                    assertEquals(a.getServerCurrentTime(), b.getServerCurrentTime());
                    assertEquals(a.getMarketPrices(), b.getMarketPrices());
                    assertEquals(1, b.getContracts().size());
                    assertEquals(a.getContracts().get(0).getContractId(), b.getContracts().get(0).getContractId());
                });

        addSample(m, ContractDetailSyncPacket.class,
                () -> {
                    var detail = new ContractDetailViewModel(
                            UUID_A, "sell", "food", 50, UUID_B, "Oakville",
                            "2m", "80E", "Open", "1.6E", "Today", "Tomorrow",
                            null, "CourierBob", "Riverside", "Tooltip",
                            "Riverside", "10E", "80E",
                            true, false, false, false, false,
                            List.of(new ContractDetailViewModel.BidDisplayInfo("Riverside", "80E", true)));
                    return new ContractDetailSyncPacket(detail, 987654L);
                },
                (a, b) -> {
                    assertEquals(a.getServerCurrentTime(), b.getServerCurrentTime());
                    assertEquals(a.getDetail().getContractId(), b.getDetail().getContractId());
                    assertEquals(a.getDetail().getDeliveryProgressDisplay(), b.getDetail().getDeliveryProgressDisplay());
                    assertEquals(a.getDetail().getCourierName(), b.getDetail().getCourierName());
                    assertEquals(a.getDetail().getBids(), b.getDetail().getBids());
                });

        addSample(m, TownOverviewSyncPacket.class,
                () -> new TownOverviewSyncPacket(
                        0.85f, "Plains", "Hamlet", "farming", 0.4f, 24000,
                        Map.of("farming", 0.5f), Map.of("basic_settlement", 1),
                        25.0f, 100L, 45000.0, 14.0f, Map.of("farming", 2.0f)),
                (a, b) -> {
                    assertEquals(a.getHappiness(), b.getHappiness(), 1e-6f);
                    assertEquals(a.getBiome(), b.getBiome());
                    assertEquals(a.getBiomeVariant(), b.getBiomeVariant());
                    assertEquals(a.getCurrentResearch(), b.getCurrentResearch());
                    assertEquals(a.getResearchProgress(), b.getResearchProgress(), 1e-6f);
                    assertEquals(a.getDailyTickInterval(), b.getDailyTickInterval());
                    assertEquals(a.getActiveProductions(), b.getActiveProductions());
                    assertEquals(a.getUpgradeLevels(), b.getUpgradeLevels());
                    assertEquals(a.getPopulationCap(), b.getPopulationCap(), 1e-6f);
                    assertEquals(a.getTotalTouristsArrived(), b.getTotalTouristsArrived());
                    assertEquals(a.getTotalTouristDistance(), b.getTotalTouristDistance(), 1e-6);
                    assertEquals(a.getBorderRadius(), b.getBorderRadius(), 1e-6f);
                    assertEquals(a.getAiScores(), b.getAiScores());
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
