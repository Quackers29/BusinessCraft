package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.economy.GraphCategory;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.packets.ui.ClientTownMapCache;
import com.quackers29.businesscraft.network.packets.ui.LeaderboardDataRequestPacket;
import com.quackers29.businesscraft.network.packets.ui.OpenPaymentBoardPacket;
import com.quackers29.businesscraft.network.packets.ui.OpenTradeMenuPacket;
import com.quackers29.businesscraft.ui.modal.specialized.TownMapModal;
import com.quackers29.businesscraft.ui.tabs.BaseTownTab;
import com.quackers29.businesscraft.ui.util.ScreenNavigationHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What each town screen button does: open a popup or child screen, or ask the server to.
 */
final class TownScreenActions implements TownBottomBar.Actions {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownScreenActions.class);

    private final TownInterfaceScreen screen;
    private final TownNamePopup namePopup;

    TownScreenActions(TownInterfaceScreen screen) {
        this.screen = screen;
        this.namePopup = new TownNamePopup(screen);
    }

    @Override
    public void onEditDetails() {
        attempt("Unable to open town name editor", namePopup::show);
    }

    @Override
    public boolean isTradingEnabled() {
        return screen.getMenu().isTradingEnabled();
    }

    @Override
    public void onTradeResources() {
        attempt("Unable to open trade interface", () -> {
            // Back returns to the tab the player came from; the server owns the trade menu.
            screen.saveActiveTab();
            PlatformAccess.getNetworkMessages().sendToServer(new OpenTradeMenuPacket(screen.getMenu().getBlockPos()));
        });
    }

    @Override
    public void onManageStorage() {
        attempt("Unable to open storage interface", () -> PlatformAccess.getNetworkMessages()
                .sendToServer(new OpenPaymentBoardPacket(screen.getMenu().getBlockPos())));
    }

    @Override
    public void onContractBoard() {
        attempt("Unable to open contract board", () -> ScreenNavigationHelper.openContractBoard(
                screen.getMinecraft(), screen.getMinecraft().player, screen.getMenu().getBlockPos()));
    }

    @Override
    public void onViewLeaderboard() {
        attempt("Unable to open ranking", () -> PlatformAccess.getNetworkMessages()
                .sendToServer(new LeaderboardDataRequestPacket(screen.getMenu().getTownName())));
    }

    @Override
    public void onViewGraphs(GraphCategory initialCategory) {
        attempt("Unable to open graphs", () -> {
            screen.saveActiveTab();
            screen.getMinecraft().setScreen(new MarketGraphScreen(screen, screen.getMenu().getBlockPos(),
                    initialCategory, "Back"));
        });
    }

    @Override
    public void onViewVisitorHistory() {
        attempt("Unable to open visitor history", () -> {
            screen.saveActiveTab();
            VisitHistoryOpener.request(screen, screen.getMenu().getBlockPos());
        });
    }

    /** The Map View button. */
    @Override
    public void onManagePlatforms() {
        attempt("Unable to open town map", () -> {
            screen.saveActiveTab();
            TownMapModal mapModal = new TownMapModal(screen, screen.getMenu().getBlockPos(),
                    closed -> screen.forceRefreshResourcesTab());
            mapModal.setTownData(ClientTownMapCache.getInstance().getAllTowns());
            screen.getMinecraft().setScreen(mapModal);
        });
    }

    /** Buttons without a screen-level action are handed to the active tab. */
    @Override
    public void onGenericAction(String action) {
        BaseTownTab tab = screen.activeTab();
        if (tab == null) {
            screen.sendChatMessage("Action: " + action);
            return;
        }
        attempt("Action: " + action, () -> tab.handleAction(action));
    }

    void close() {
        namePopup.close();
    }

    private void attempt(String failureMessage, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            LOGGER.error(failureMessage, e);
            screen.sendChatMessage(failureMessage);
        }
    }
}
