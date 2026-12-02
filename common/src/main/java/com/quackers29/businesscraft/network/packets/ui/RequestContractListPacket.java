package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModelBuilder;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-to-server packet requesting a paginated list of contracts for a specific tab.
 * Server responds with ContractListSyncPacket.
 */
public class RequestContractListPacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(RequestContractListPacket.class);
    private final String tab; // "auction", "active", "history"
    private final int page;
    private final int pageSize;
    private final boolean showAll; // For history tab: true = fetch all, false = fetch last 50

    public RequestContractListPacket(String tab, int page, int pageSize) {
        this(tab, page, pageSize, false);
    }

    public RequestContractListPacket(String tab, int page, int pageSize, boolean showAll) {
        this.tab = tab;
        this.page = page;
        this.pageSize = pageSize;
        this.showAll = showAll;
    }

    public RequestContractListPacket(FriendlyByteBuf buf) {
        this.tab = buf.readUtf(ServerPacketGuards.maxPacketStringLength());
        this.page = buf.readInt();
        this.pageSize = buf.readInt();
        this.showAll = buf.readBoolean();
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUtf(tab != null ? tab : "", ServerPacketGuards.maxPacketStringLength());
        buf.writeInt(page);
        buf.writeInt(pageSize);
        buf.writeBoolean(showAll);
    }

    public static void encode(RequestContractListPacket msg, FriendlyByteBuf buf) {
        msg.write(buf);
    }

    public static RequestContractListPacket decode(FriendlyByteBuf buf) {
        return new RequestContractListPacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = context.sender();
            if (player != null) {
                net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) player.level();
                ContractBoard board = ContractBoard.get(level);

                ContractSummaryViewModelBuilder.Tab tabType = parseTab(tab);
                if (tabType == null) {
                    LOGGER.warn("Invalid tab type '{}' requested by {}", tab, player.getName().getString());
                    return;
                }

                // Clamp client-supplied paging parameters against configured bounds
                int clampedPage = ServerPacketGuards.clampPageIndex(page);
                int clampedPageSize = ServerPacketGuards.clampContractPageSize(pageSize);
                if (clampedPage != page || clampedPageSize != pageSize) {
                    LOGGER.debug("Clamped RequestContractListPacket from {}: page {}->{}, pageSize {}->{}",
                            player.getName().getString(), page, clampedPage, pageSize, clampedPageSize);
                }

                // For history tab: default to last N, or all if showAll=true
                long serverTime = System.currentTimeMillis();
                int effectivePageSize = clampedPageSize;
                if (tabType == ContractSummaryViewModelBuilder.Tab.HISTORY && !showAll) {
                    effectivePageSize = Math.max(1, ConfigLoader.contractHistoryLimit);
                } else if (tabType == ContractSummaryViewModelBuilder.Tab.HISTORY && showAll) {
                    // Fetch all: one page the size of the board (never Integer.MAX_VALUE, which overflows paging).
                    effectivePageSize = Math.max(1, board.getContracts().size());
                }

                ContractSummaryViewModelBuilder.ContractListResult result =
                        ContractSummaryViewModelBuilder.build(
                                board.getContracts(),
                                tabType,
                                clampedPage,
                                effectivePageSize,
                                player,
                                serverTime
                        );

                ContractListSyncPacket response = new ContractListSyncPacket(
                        tab,
                        result,
                        serverTime,
                        board.getAllMarketPrices()
                );

                PlatformAccess.getNetworkMessages().sendToPlayer(response, player);
            }
        });
    }

    private static ContractSummaryViewModelBuilder.Tab parseTab(String tab) {
        return switch (tab.toLowerCase()) {
            case "auction" -> ContractSummaryViewModelBuilder.Tab.AUCTION;
            case "active" -> ContractSummaryViewModelBuilder.Tab.ACTIVE;
            case "history" -> ContractSummaryViewModelBuilder.Tab.HISTORY;
            default -> null;
        };
    }

    // Getters
    public String getTab() { return tab; }
    public int getPage() { return page; }
    public int getPageSize() { return pageSize; }
    public boolean isShowAll() { return showAll; }
}

