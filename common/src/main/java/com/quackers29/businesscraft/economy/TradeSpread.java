package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.town.Town;

import java.util.UUID;

/**
 * The margin a town takes on player trades, as multiples of its price.
 *
 * @param playerPays     multiple a player pays to buy from the town
 * @param playerReceives multiple the town pays a player who sells to it
 */
public record TradeSpread(double playerPays, double playerReceives) {
    public static final TradeSpread STANDARD = new TradeSpread(1.25, 0.75);

    /** The spread a player gets at a town. Everyone gets the standard one; reputation can change it here. */
    public static TradeSpread forPlayer(UUID player, Town town) {
        return STANDARD;
    }
}
