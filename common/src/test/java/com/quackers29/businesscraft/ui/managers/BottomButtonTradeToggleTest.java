package com.quackers29.businesscraft.ui.managers;

import com.quackers29.businesscraft.ui.util.UiButtonIds;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BottomButtonTradeToggleTest {

    private final List<String> actions = new ArrayList<>();

    private BottomButtonManager resourcesTab(boolean tradingEnabled) {
        BottomButtonManager manager = new BottomButtonManager((BottomButtonManager.ButtonActionHandler) Proxy
                .newProxyInstance(getClass().getClassLoader(),
                        new Class<?>[] { BottomButtonManager.ButtonActionHandler.class }, (proxy, method, args) -> {
                            if (method.getName().equals("isTradingEnabled")) {
                                return tradingEnabled;
                            }
                            actions.add(method.getName());
                            return null;
                        }));
        manager.updateScreenPosition(0, 0, 256, 200);
        manager.updateBottomButtons("resources");
        return manager;
    }

    @Test
    void tradeStaysShownButCannotBePressedWhileTradingIsOff() {
        BottomButtonManager manager = resourcesTab(false);

        assertTrue(manager.getBottomButtonsGrid().buttonIds().contains(UiButtonIds.TRADE));
        assertFalse(manager.getBottomButtonsGrid().invokeButtonById(UiButtonIds.TRADE));
        assertEquals(List.of(), actions);
    }

    @Test
    void tradeOpensTheTradeScreenWhileTradingIsOn() {
        BottomButtonManager manager = resourcesTab(true);

        assertTrue(manager.getBottomButtonsGrid().invokeButtonById(UiButtonIds.TRADE));
        assertEquals(List.of("onTradeResources"), actions);
    }
}
