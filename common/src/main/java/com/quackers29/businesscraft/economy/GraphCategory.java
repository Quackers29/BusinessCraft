package com.quackers29.businesscraft.economy;

/** The tabs of the Town Centre graph screen. */
public enum GraphCategory {
    STATS("Stats"),
    STOCK("Stock"),
    PRICES("Prices");

    private final String label;

    GraphCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
