package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.ui.util.UiButtonIds;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TownBottomBarTradeToggleTest {

    private final List<String> actions = new ArrayList<>();

    private TownBottomBar resourcesTab(boolean tradingEnabled) {
        TownBottomBar manager = new TownBottomBar((TownBottomBar.Actions) Proxy
                .newProxyInstance(getClass().getClassLoader(),
                        new Class<?>[] { TownBottomBar.Actions.class }, (proxy, method, args) -> {
                            if (method.getName().equals("isTradingEnabled")) {
                                return tradingEnabled;
                            }
                            actions.add(method.getName());
                            return null;
                        }));
        manager.updateScreenPosition(0, 0, 256, 200, 10, 30);
        manager.updateBottomButtons("resources");
        return manager;
    }

    @Test
    void tradeStaysShownButCannotBePressedWhileTradingIsOff() {
        TownBottomBar manager = resourcesTab(false);

        assertTrue(manager.getBottomButtonsGrid().buttonIds().contains(UiButtonIds.TRADE));
        assertFalse(manager.getBottomButtonsGrid().invokeButtonById(UiButtonIds.TRADE));
        assertEquals(List.of(), actions);
    }

    @Test
    void tradeOpensTheTradeScreenWhileTradingIsOn() {
        TownBottomBar manager = resourcesTab(true);

        assertTrue(manager.getBottomButtonsGrid().invokeButtonById(UiButtonIds.TRADE));
        assertEquals(List.of("onTradeResources"), actions);
    }
}
