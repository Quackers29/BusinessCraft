package com.quackers29.businesscraft.economy;

import java.util.Map;

/** The global price per unit of every listed resource at one moment of server game time. */
public record PriceSample(long gameTime, Map<String, Float> prices) {
    public PriceSample {
        prices = Map.copyOf(prices);
    }
}
