package com.quackers29.businesscraft.config;

/** Auctions, courier delivery and automatic town contracts. */
public final class ContractConfig implements ConfigDomain {
    private static volatile ContractConfig current = new ContractConfig();

    /** The settings in force. */
    public static ContractConfig get() {
        return current;
    }

    /** Publishes a new set of settings. */
    public static void use(ContractConfig config) {
        current = config;
    }

    public boolean enabled = true;
    public double auctionDurationMinutes = 1.0;
    public double courierAcceptanceMinutes = 2.0;
    public double courierDeliveryMinutesPerMeter = 0.05;
    public double snailMailDeliveryMinutesPerMeter = 0.1;
    public double courierBlocksPerEmerald = 10.0;
    public int maxActivePerTown = 3;
    public double maxBidMultiplier = 3.0;
    public double wantedBidMultiplier = 5.0;
    public int maxSellQuantity = 10000;
    public double minSellPrice = 0.05;
    /** Unsold auctions in a row before a town stops listing that resource for a while. 0 never pauses. */
    public int relistMaxFailures = 3;
    /** Base minutes a town waits before listing a resource again after relistMaxFailures unsold auctions; doubles on consecutive pauses without a sale (up to 16x). */
    public double relistPauseMinutes = 20.0;
    /** Share the asking price falls with each unsold auction of a resource in a row, down to the seller's cost. */
    public double relistPriceDrop = 0.1;
    /** Percent of its storage cap above which a seller's floor falls towards nothing at a full store. */
    public int distressStoragePercent = 80;

    @Override
    public void read(ConfigReader in) {
        enabled = in.bool("contracts.enabled", enabled);
        auctionDurationMinutes = in.decimal("contracts.auctionDurationMinutes", auctionDurationMinutes);
        courierAcceptanceMinutes = in.decimal("contracts.courierAcceptanceMinutes", courierAcceptanceMinutes);
        courierDeliveryMinutesPerMeter = in.decimal("contracts.courierDeliveryMinutesPerMeter", courierDeliveryMinutesPerMeter);
        snailMailDeliveryMinutesPerMeter = in.decimal("contracts.snailMailDeliveryMinutesPerMeter", snailMailDeliveryMinutesPerMeter);
        courierBlocksPerEmerald = in.positiveDecimal("contracts.courierBlocksPerEmerald", courierBlocksPerEmerald);
        maxActivePerTown = in.positiveInt("contracts.maxActivePerTown", maxActivePerTown);
        maxBidMultiplier = in.positiveDecimal("contracts.maxBidMultiplier", maxBidMultiplier);
        wantedBidMultiplier = in.positiveDecimal("contracts.wantedBidMultiplier", wantedBidMultiplier);
        maxSellQuantity = in.positiveInt("contracts.maxSellQuantity", maxSellQuantity);
        minSellPrice = in.positiveDecimal("contracts.minSellPrice", minSellPrice);
        relistMaxFailures = in.nonNegativeInt("contracts.relistMaxFailures", relistMaxFailures);
        relistPauseMinutes = in.decimal("contracts.relistPauseMinutes", relistPauseMinutes);
        relistPriceDrop = in.share("contracts.relistPriceDrop", relistPriceDrop);
        distressStoragePercent = Math.min(100, in.nonNegativeInt("contracts.distressStoragePercent",
                distressStoragePercent));
    }

    @Override
    public void write(ConfigWriter out) {
        out.set("contracts.enabled", enabled,
                " Enable contract system (auction, bidding, delivery)");
        out.set("contracts.auctionDurationMinutes", auctionDurationMinutes,
                " Auction duration in minutes");
        out.set("contracts.courierAcceptanceMinutes", courierAcceptanceMinutes,
                " Courier acceptance window in minutes");
        out.set("contracts.courierDeliveryMinutesPerMeter", courierDeliveryMinutesPerMeter,
                " Courier delivery time per meter (minutes)");
        out.set("contracts.snailMailDeliveryMinutesPerMeter", snailMailDeliveryMinutesPerMeter,
                " Snail mail delivery time per meter (minutes)");
        out.set("contracts.courierBlocksPerEmerald", courierBlocksPerEmerald,
                " Blocks between two towns that cost one emerald of courier fee.");
        out.set("contracts.maxActivePerTown", maxActivePerTown,
                " Most contracts one town may have active at once.");
        out.set("contracts.maxBidMultiplier", maxBidMultiplier,
                " A town's total bid budget is at most this times the base price.");
        out.set("contracts.wantedBidMultiplier", wantedBidMultiplier,
                " Same as maxBidMultiplier, but for items the town has marked as wanted.");
        out.set("contracts.maxSellQuantity", maxSellQuantity,
                " Most units a town offers in one automatic sell contract.");
        out.set("contracts.minSellPrice", minSellPrice,
                " Lowest unit price a town sets on an automatic sell contract.");
        out.set("contracts.relistMaxFailures", relistMaxFailures,
                " Unsold auctions in a row (no bids) before a town stops listing that resource for relistPauseMinutes. 0 never pauses");
        out.set("contracts.relistPauseMinutes", relistPauseMinutes,
                " Minutes a town waits before listing a resource again after relistMaxFailures unsold auctions in a row");
        out.set("contracts.relistPriceDrop", relistPriceDrop,
                " Share (0 to 1) a town lowers its asking price with each unsold auction of a resource since its last sale. It never asks less than its floor (its own cost of making the good, lowered by a full store or a lack of money)");
        out.set("contracts.distressStoragePercent", distressStoragePercent,
                " Percent of its storage cap (or its sell target, if higher) above which a town's selling floor falls from its own cost to nothing at a full store");
    }
}
