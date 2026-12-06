package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.TownMarket;
import com.quackers29.businesscraft.economy.TradePricing;
import com.quackers29.businesscraft.economy.TradeSpread;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.town.Town;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Players for the {@code players} profile: every visit one player sells raw goods to each town and buys
 * back the town's fullest stock, through the same quote, spread, pricing and stock calls as the trade desk
 * (no menu, no budget, no items). A sale never takes a town over its storage cap. Each trade is logged so
 * the report's stock ledger can follow it.
 * Couriers and tourist fares need a world and are not simulated.
 */
final class SimPlayers {
    /** Production-hours between visits. */
    static final double VISIT_HOURS = 2.0;
    /** What a visiting player brings to every town: raw goods, plus iron and coal nobody makes. */
    static final Map<String, Integer> SELLS = Map.of("wood", 64, "iron", 16, "coal", 16);
    static final int BUYS = 32;
    private static final UUID PLAYER = UUID.nameUUIDFromBytes("businesscraft:sim-player".getBytes());
    private static final List<String> NOT_BOUGHT = List.of("money", "pop", "happiness", "tourist", "tourism",
            "tourism_dist", "wu");

    private final long visitTicks;
    long sales;
    long purchases;

    SimPlayers(double timeScale) {
        this.visitTicks = Math.max(1L, Math.round(VISIT_HOURS * ProductionReport.TICKS_PER_PRODUCTION_HOUR
                / timeScale));
    }

    void tick(long tick, List<Town> towns) {
        // The first visit is on the first tick, then one every visitTicks.
        if ((tick - 1) % visitTicks != 0) {
            return;
        }
        for (Town town : towns) {
            for (Map.Entry<String, Integer> sale : new java.util.TreeMap<>(SELLS).entrySet()) {
                sell(town, sale.getKey(), sale.getValue());
            }
            String fullest = fullest(town);
            if (fullest != null) {
                buy(town, fullest, BUYS);
            }
        }
    }

    private void sell(Town town, String resource, int wanted) {
        if (!GlobalMarket.get().isListed(resource)) {
            return;
        }
        // A town takes no more than fits, counting what is held, escrowed and on its way, as at the trade desk
        double room = town.getStorageCap(resource) - town.getTotalResourceCount(resource)
                - town.getContracts().getInTransitResourceCount(resource);
        int count = (int) Math.min(wanted, Math.max(0, Math.floor(room)));
        if (count <= 0) {
            return;
        }
        double value = TownMarket.quote(town, resource, 1f).saleValue(count)
                * TradeSpread.forPlayer(PLAYER, town).playerReceives();
        long funds = town.getResourceCount(Currency.ledgerId());
        int payment = TradePricing.saleValue(value, funds, EconomyConfig.get().tradingMaxPaymentPerTrade);
        if (payment <= 0) {
            return;
        }
        town.depositUnits(resource, count);
        long paid = town.getStockService().payCost(Currency.ledgerId(), payment);
        GlobalMarket.get().recordPlayerSale(resource, count);
        Map<String, Long> delta = new LinkedHashMap<>();
        delta.put(resource, (long) count);
        delta.put(Currency.ledgerId(), -paid);
        ProductionEvents.playerTrade(town, resource, delta);
        sales++;
    }

    private void buy(Town town, String resource, int count) {
        if (!GlobalMarket.get().isListed(resource) || town.getResourceCount(resource) < count) {
            return;
        }
        int cost = TradePricing.purchaseCost(TownMarket.quote(town, resource, 1f).purchaseValue(count)
                * TradeSpread.forPlayer(PLAYER, town).playerPays());
        if (cost < 0) {
            return;
        }
        long taken = town.getStockService().payCost(resource, count);
        town.depositUnits(Currency.ledgerId(), cost);
        GlobalMarket.get().recordPlayerPurchase(resource, count);
        Map<String, Long> delta = new LinkedHashMap<>();
        delta.put(resource, -taken);
        delta.put(Currency.ledgerId(), (long) cost);
        ProductionEvents.playerTrade(town, resource, delta);
        purchases++;
    }

    /** The traded resource the town holds most of, as a share of its cap. */
    private static String fullest(Town town) {
        String best = null;
        double bestShare = 0;
        for (Map.Entry<String, Long> entry : new java.util.TreeMap<>(town.getAllResources()).entrySet()) {
            String id = entry.getKey();
            float cap = town.getStorageCap(id);
            if (NOT_BOUGHT.contains(id) || cap <= 0 || !GlobalMarket.get().isListed(id)) {
                continue;
            }
            double share = entry.getValue() / (double) cap;
            if (share > bestShare) {
                bestShare = share;
                best = id;
            }
        }
        return best;
    }
}
