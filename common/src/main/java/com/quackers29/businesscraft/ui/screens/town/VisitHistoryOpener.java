package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.api.ITownDataProvider.VisitHistoryRecord;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.client.ClientStateReset;
import com.quackers29.businesscraft.network.packets.ui.VisitHistoryRequestPacket;
import com.quackers29.businesscraft.network.packets.ui.VisitHistoryResponsePacket;
import com.quackers29.businesscraft.ui.modal.factories.BCModalGridFactory;
import com.quackers29.businesscraft.ui.modal.specialized.BCModalGridScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Opens the visitor history list once the server has answered with fresh entries.
 */
public class VisitHistoryOpener {
    private static final Logger LOGGER = LoggerFactory.getLogger(VisitHistoryOpener.class);

    private record PendingOpen(Screen parentScreen, BlockPos blockPos) {
    }

    private static PendingOpen pendingOpen;

    static {
        ClientStateReset.register("visitorHistory", () -> pendingOpen = null);
    }

    /**
     * Requests fresh visit history from the server, then opens the screen when the response arrives.
     */
    static void request(Screen parentScreen, BlockPos blockPos) {
        rememberPendingOpen(parentScreen, blockPos);
        PlatformAccess.getNetworkMessages().sendToServer(new VisitHistoryRequestPacket(blockPos));
    }

    static void rememberPendingOpen(Screen parentScreen, BlockPos blockPos) {
        pendingOpen = new PendingOpen(parentScreen, blockPos);
    }

    static boolean hasPendingOpen() {
        return pendingOpen != null;
    }

    /**
     * Opens the visitor history screen using server-authoritative data.
     */
    public static void openFromServerResponse(VisitHistoryResponsePacket packet) {
        PendingOpen pending = pendingOpen;
        pendingOpen = null;
        if (pending == null) {
            LOGGER.warn("Visit history response with no pending open request");
            return;
        }
        if (packet.getBlockPos() != null && !packet.getBlockPos().equals(pending.blockPos())) {
            LOGGER.warn("Visit history response block pos mismatch: expected {}, got {}",
                    pending.blockPos(), packet.getBlockPos());
        }

        List<VisitHistoryRecord> visitHistory = new ArrayList<>();
        Map<UUID, String> townNames = new HashMap<>();
        for (VisitHistoryResponsePacket.Entry entry : packet.getEntries()) {
            visitHistory.add(new VisitHistoryRecord(
                    entry.timestamp(),
                    entry.originTownId(),
                    entry.count(),
                    entry.originPos()));
            if (entry.originTownId() != null && entry.originTownName() != null) {
                townNames.put(entry.originTownId(), entry.originTownName());
            }
        }

        Function<UUID, String> townNameLookup = townId -> {
            if (townId == null) {
                return "Unknown";
            }
            String name = townNames.get(townId);
            if (name != null && !name.isEmpty()) {
                return name;
            }
            return "Town-" + townId.toString().substring(0, 8);
        };

        BCModalGridScreen<VisitHistoryRecord> visitorScreen = BCModalGridFactory.createVisitorHistoryScreen(
                Component.literal("Town Visitor History"),
                pending.parentScreen(),
                visitHistory,
                closed -> {
                    // Tab data arrives through the normal sync; nothing to refresh on close.
                },
                townNameLookup,
                pending.blockPos());

        visitorScreen.withBackButtonText("Back")
                .withTitleScale(1.0f)
                .withRowHeight(20);

        if (PlatformAccess.getClient() != null
                && PlatformAccess.getClient().getMinecraft() instanceof Minecraft minecraft) {
            minecraft.setScreen(visitorScreen);
        }
    }
}
