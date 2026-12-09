package com.quackers29.businesscraft.ui.util;

/**
 * Stable element IDs for UI buttons across BusinessCraft screens.
 */
public final class UiButtonIds {
    public static final String RANKING = "town.bottom.ranking";
    public static final String MAP_VIEW = "town.bottom.map";
    public static final String TRADE = "town.bottom.trade";
    public static final String PAYMENT = "town.bottom.payment";
    public static final String CONTRACTS = "town.bottom.contracts";
    public static final String GRAPHS = "town.bottom.graphs";
    public static final String EDIT_NAME = "town.bottom.edit_name";
    public static final String PRODUCTION = "town.bottom.production";
    public static final String UPGRADES = "town.bottom.upgrades";
    public static final String VIEW_VISITORS = "town.bottom.view_visitors";
    public static final String SETTINGS_SET_PLATFORMS = "town.settings.set_platforms";
    public static final String PLATFORM_DESTINATIONS = "platform.destinations";
    public static final String CONTRACT_VIEW = "contract.view";

    private UiButtonIds() {
    }

    public static String platformDestinations(int rowIndex) {
        return PLATFORM_DESTINATIONS + "." + rowIndex;
    }
}
