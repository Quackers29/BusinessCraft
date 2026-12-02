package com.quackers29.businesscraft.network;

import com.quackers29.businesscraft.network.PacketDescriptor.Direction;
import com.quackers29.businesscraft.network.packets.MarketViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.ProductionViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.ResourceViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.TownInterfaceViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.TradingViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.UpgradeViewModelSyncPacket;
import com.quackers29.businesscraft.network.packets.debug.RequestTownDataPacket;
import com.quackers29.businesscraft.network.packets.debug.TownDataResponsePacket;
import com.quackers29.businesscraft.network.packets.misc.PaymentResultPacket;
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
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Single source of truth for every BusinessCraft network packet.
 * Both Forge and Fabric loaders iterate {@link #ALL} to register codecs and handlers.
 */
public final class CommonPackets {
    public static final String MOD_ID = "businesscraft";

    public static final List<PacketDescriptor<?>> ALL = List.of(
            // --- Client -> Server (C2S) ---
            c2s("toggle_tourist_spawning", ToggleTouristSpawningPacket.class,
                    ToggleTouristSpawningPacket::toBytes, ToggleTouristSpawningPacket::new,
                    ToggleTouristSpawningPacket::handle),
            c2s("set_town_name", SetTownNamePacket.class,
                    SetTownNamePacket::encode, SetTownNamePacket::decode,
                    SetTownNamePacket::handle),

            c2s("set_platform_area", SetPlatformAreaPacket.class,
                    SetPlatformAreaPacket::encode, SetPlatformAreaPacket::decode,
                    SetPlatformAreaPacket::handle),
            c2s("set_platform_enabled", SetPlatformEnabledPacket.class,
                    SetPlatformEnabledPacket::encode, SetPlatformEnabledPacket::decode,
                    SetPlatformEnabledPacket::handle),
            c2s("set_platform_path", SetPlatformPathPacket.class,
                    SetPlatformPathPacket::encode, SetPlatformPathPacket::decode,
                    SetPlatformPathPacket::handle),
            c2s("reset_platform_path", ResetPlatformPathPacket.class,
                    ResetPlatformPathPacket::encode, ResetPlatformPathPacket::decode,
                    ResetPlatformPathPacket::handle),
            c2s("set_platform_path_creation_mode", SetPlatformPathCreationModePacket.class,
                    SetPlatformPathCreationModePacket::encode, SetPlatformPathCreationModePacket::decode,
                    SetPlatformPathCreationModePacket::handle),
            c2s("set_platform_destination", SetPlatformDestinationPacket.class,
                    SetPlatformDestinationPacket::encode, SetPlatformDestinationPacket::decode,
                    SetPlatformDestinationPacket::handle),
            c2s("set_platform_destination_mode", SetPlatformDestinationModePacket.class,
                    SetPlatformDestinationModePacket::encode, SetPlatformDestinationModePacket::decode,
                    SetPlatformDestinationModePacket::handle),
            c2s("clear_platform_learned_routes", ClearPlatformLearnedRoutesPacket.class,
                    ClearPlatformLearnedRoutesPacket::encode, ClearPlatformLearnedRoutesPacket::decode,
                    ClearPlatformLearnedRoutesPacket::handle),

            c2s("open_destinations_ui", OpenDestinationsUIPacket.class,
                    OpenDestinationsUIPacket::encode, OpenDestinationsUIPacket::decode,
                    OpenDestinationsUIPacket::handle),
            c2s("player_exit_ui", PlayerExitUIPacket.class,
                    PlayerExitUIPacket::encode, PlayerExitUIPacket::decode,
                    PlayerExitUIPacket::handle),
            c2s("boundary_sync_request", BoundarySyncRequestPacket.class,
                    BoundarySyncRequestPacket::encode, BoundarySyncRequestPacket::decode,
                    BoundarySyncRequestPacket::handle),
            c2s("request_town_platform_data", RequestTownPlatformDataPacket.class,
                    RequestTownPlatformDataPacket::encode, RequestTownPlatformDataPacket::decode,
                    RequestTownPlatformDataPacket::handle),
            c2s("request_town_map_data", RequestTownMapDataPacket.class,
                    RequestTownMapDataPacket::encode, RequestTownMapDataPacket::decode,
                    RequestTownMapDataPacket::handle),

            c2s("trade_resource", TradeResourcePacket.class,
                    TradeResourcePacket::encode, TradeResourcePacket::decode,
                    TradeResourcePacket::handle),
            c2s("communal_storage", CommunalStoragePacket.class,
                    CommunalStoragePacket::encode, CommunalStoragePacket::decode,
                    CommunalStoragePacket::handle),
            c2s("payment_board_request", PaymentBoardRequestPacket.class,
                    PaymentBoardRequestPacket::encode, PaymentBoardRequestPacket::decode,
                    PaymentBoardRequestPacket::handle),
            c2s("payment_board_claim", PaymentBoardClaimPacket.class,
                    PaymentBoardClaimPacket::encode, PaymentBoardClaimPacket::decode,
                    PaymentBoardClaimPacket::handle),
            c2s("buffer_storage", BufferStoragePacket.class,
                    BufferStoragePacket::encode, BufferStoragePacket::decode,
                    BufferStoragePacket::handle),
            c2s("personal_storage", PersonalStoragePacket.class,
                    PersonalStoragePacket::encode, PersonalStoragePacket::decode,
                    PersonalStoragePacket::handle),
            c2s("personal_storage_request", PersonalStorageRequestPacket.class,
                    PersonalStorageRequestPacket::encode, PersonalStorageRequestPacket::decode,
                    PersonalStorageRequestPacket::handle),

            c2s("request_town_data", RequestTownDataPacket.class,
                    RequestTownDataPacket::encode, RequestTownDataPacket::decode,
                    RequestTownDataPacket::handle),

            c2s("open_payment_board", OpenPaymentBoardPacket.class,
                    OpenPaymentBoardPacket::encode, OpenPaymentBoardPacket::decode,
                    OpenPaymentBoardPacket::handle),
            c2s("open_contract_board", OpenContractBoardPacket.class,
                    OpenContractBoardPacket::encode, OpenContractBoardPacket::decode,
                    OpenContractBoardPacket::handle),
            c2s("open_town_interface", OpenTownInterfacePacket.class,
                    OpenTownInterfacePacket::encode, OpenTownInterfacePacket::decode,
                    OpenTownInterfacePacket::handle),
            c2s("bid_contract", BidContractPacket.class,
                    BidContractPacket::encode, BidContractPacket::decode,
                    BidContractPacket::handle),
            c2s("request_contract_list", RequestContractListPacket.class,
                    RequestContractListPacket::encode, RequestContractListPacket::decode,
                    RequestContractListPacket::handle),
            c2s("request_contract_detail", RequestContractDetailPacket.class,
                    RequestContractDetailPacket::encode, RequestContractDetailPacket::decode,
                    RequestContractDetailPacket::handle),
            c2s("leaderboard_data_request", LeaderboardDataRequestPacket.class,
                    LeaderboardDataRequestPacket::encode, LeaderboardDataRequestPacket::decode,
                    LeaderboardDataRequestPacket::handle),
            c2s("visit_history_request", VisitHistoryRequestPacket.class,
                    VisitHistoryRequestPacket::encode, VisitHistoryRequestPacket::decode,
                    VisitHistoryRequestPacket::handle),

            // --- Server -> Client (S2C) ---
            s2c("refresh_platforms", RefreshPlatformsPacket.class,
                    RefreshPlatformsPacket::encode, RefreshPlatformsPacket::decode,
                    RefreshPlatformsPacket::handle),
            s2c("refresh_destinations", RefreshDestinationsPacket.class,
                    RefreshDestinationsPacket::encode, RefreshDestinationsPacket::decode,
                    RefreshDestinationsPacket::handle),
            s2c("platform_visualization", PlatformVisualizationPacket.class,
                    PlatformVisualizationPacket::encode, PlatformVisualizationPacket::decode,
                    PlatformVisualizationPacket::handle),
            s2c("boundary_sync_response", BoundarySyncResponsePacket.class,
                    BoundarySyncResponsePacket::encode, BoundarySyncResponsePacket::decode,
                    BoundarySyncResponsePacket::handle),
            s2c("town_map_data_response", TownMapDataResponsePacket.class,
                    TownMapDataResponsePacket::encode, TownMapDataResponsePacket::decode,
                    TownMapDataResponsePacket::handle),
            s2c("town_platform_data_response", TownPlatformDataResponsePacket.class,
                    TownPlatformDataResponsePacket::encode, TownPlatformDataResponsePacket::decode,
                    TownPlatformDataResponsePacket::handle),

            s2c("communal_storage_response", CommunalStorageResponsePacket.class,
                    CommunalStorageResponsePacket::encode, CommunalStorageResponsePacket::decode,
                    CommunalStorageResponsePacket::handle),
            s2c("payment_board_response", PaymentBoardResponsePacket.class,
                    PaymentBoardResponsePacket::encode, PaymentBoardResponsePacket::decode,
                    PaymentBoardResponsePacket::handle),
            s2c("buffer_storage_response", BufferStorageResponsePacket.class,
                    BufferStorageResponsePacket::encode, BufferStorageResponsePacket::decode,
                    BufferStorageResponsePacket::handle),
            s2c("buffer_slot_storage_response", BufferSlotStorageResponsePacket.class,
                    BufferSlotStorageResponsePacket::encode, BufferSlotStorageResponsePacket::decode,
                    BufferSlotStorageResponsePacket::handle),
            s2c("personal_storage_response", PersonalStorageResponsePacket.class,
                    PersonalStorageResponsePacket::encode, PersonalStorageResponsePacket::decode,
                    PersonalStorageResponsePacket::handle),
            s2c("payment_result", PaymentResultPacket.class,
                    PaymentResultPacket::encode, PaymentResultPacket::decode,
                    PaymentResultPacket::handle),
            s2c("town_data_response", TownDataResponsePacket.class,
                    TownDataResponsePacket::encode, TownDataResponsePacket::decode,
                    TownDataResponsePacket::handle),

            s2c("resource_view_model_sync", ResourceViewModelSyncPacket.class,
                    ResourceViewModelSyncPacket::encode, ResourceViewModelSyncPacket::decode,
                    ResourceViewModelSyncPacket::handle),
            s2c("production_view_model_sync", ProductionViewModelSyncPacket.class,
                    ProductionViewModelSyncPacket::encode, ProductionViewModelSyncPacket::decode,
                    ProductionViewModelSyncPacket::handle),
            s2c("upgrade_view_model_sync", UpgradeViewModelSyncPacket.class,
                    UpgradeViewModelSyncPacket::encode, UpgradeViewModelSyncPacket::decode,
                    UpgradeViewModelSyncPacket::handle),
            s2c("market_view_model_sync", MarketViewModelSyncPacket.class,
                    MarketViewModelSyncPacket::encode, MarketViewModelSyncPacket::decode,
                    MarketViewModelSyncPacket::handle),
            s2c("town_interface_view_model_sync", TownInterfaceViewModelSyncPacket.class,
                    TownInterfaceViewModelSyncPacket::encode, TownInterfaceViewModelSyncPacket::decode,
                    TownInterfaceViewModelSyncPacket::handle),
            s2c("trading_view_model_sync", TradingViewModelSyncPacket.class,
                    TradingViewModelSyncPacket::encode, TradingViewModelSyncPacket::decode,
                    TradingViewModelSyncPacket::handle),

            s2c("contract_sync", ContractSyncPacket.class,
                    ContractSyncPacket::encode, ContractSyncPacket::decode,
                    ContractSyncPacket::handle),
            s2c("contract_list_sync", ContractListSyncPacket.class,
                    ContractListSyncPacket::encode, ContractListSyncPacket::decode,
                    ContractListSyncPacket::handle),
            s2c("contract_detail_sync", ContractDetailSyncPacket.class,
                    ContractDetailSyncPacket::encode, ContractDetailSyncPacket::decode,
                    ContractDetailSyncPacket::handle),
            s2c("town_overview_sync", TownOverviewSyncPacket.class,
                    TownOverviewSyncPacket::encode, TownOverviewSyncPacket::decode,
                    TownOverviewSyncPacket::handle),
            s2c("leaderboard_data_response", LeaderboardDataResponsePacket.class,
                    LeaderboardDataResponsePacket::encode, LeaderboardDataResponsePacket::decode,
                    LeaderboardDataResponsePacket::handle),
            s2c("visit_history_response", VisitHistoryResponsePacket.class,
                    VisitHistoryResponsePacket::encode, VisitHistoryResponsePacket::decode,
                    VisitHistoryResponsePacket::handle)
    );

    private static final Map<Class<?>, PacketDescriptor<?>> BY_TYPE;
    private static final Map<ResourceLocation, PacketDescriptor<?>> BY_ID;

    static {
        Map<Class<?>, PacketDescriptor<?>> byType = new HashMap<>(ALL.size() * 2);
        Map<ResourceLocation, PacketDescriptor<?>> byId = new HashMap<>(ALL.size() * 2);
        for (PacketDescriptor<?> descriptor : ALL) {
            if (byType.put(descriptor.type(), descriptor) != null) {
                throw new IllegalStateException("Duplicate packet type registered: " + descriptor.type().getName());
            }
            if (byId.put(descriptor.id(), descriptor) != null) {
                throw new IllegalStateException("Duplicate packet id registered: " + descriptor.id());
            }
        }
        BY_TYPE = Map.copyOf(byType);
        BY_ID = Map.copyOf(byId);
    }

    private CommonPackets() {
    }

    private static <T extends BCPacket> PacketDescriptor<T> c2s(
            String path,
            Class<T> type,
            BiConsumer<T, FriendlyByteBuf> encoder,
            Function<FriendlyByteBuf, T> decoder,
            BiConsumer<T, PacketContext> handler) {
        return new PacketDescriptor<>(new ResourceLocation(MOD_ID, path), Direction.C2S, type, encoder, decoder, handler);
    }

    private static <T extends BCPacket> PacketDescriptor<T> s2c(
            String path,
            Class<T> type,
            BiConsumer<T, FriendlyByteBuf> encoder,
            Function<FriendlyByteBuf, T> decoder,
            BiConsumer<T, PacketContext> handler) {
        return new PacketDescriptor<>(new ResourceLocation(MOD_ID, path), Direction.S2C, type, encoder, decoder, handler);
    }

    @SuppressWarnings("unchecked")
    public static <T extends BCPacket> PacketDescriptor<T> descriptorFor(T packet) {
        if (packet == null) {
            throw new IllegalArgumentException("Packet cannot be null");
        }
        PacketDescriptor<?> descriptor = BY_TYPE.get(packet.getClass());
        if (descriptor == null) {
            throw new IllegalArgumentException("Unregistered packet type: " + packet.getClass().getName());
        }
        return (PacketDescriptor<T>) descriptor;
    }

    public static PacketDescriptor<?> byType(Class<?> type) {
        return BY_TYPE.get(type);
    }

    public static PacketDescriptor<?> byId(ResourceLocation id) {
        return BY_ID.get(id);
    }
}
