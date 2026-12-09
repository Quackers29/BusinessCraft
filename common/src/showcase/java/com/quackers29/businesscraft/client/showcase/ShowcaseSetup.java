package com.quackers29.businesscraft.client.showcase;

import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.GraphHistory;
import com.quackers29.businesscraft.economy.HistoryTime;
import com.quackers29.businesscraft.economy.TownGraphMetrics;
import com.quackers29.businesscraft.menu.TradeMenu;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.service.TownStockService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * Server-side world preparation for showcase routes (platforms, contracts, etc.).
 */
public final class ShowcaseSetup {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/Showcase");
    private static volatile boolean prepared;

    private ShowcaseSetup() {
    }

    public static void prepareOnce(MinecraftServer server, BlockPos townPos) {
        if (prepared || server == null || townPos == null) {
            return;
        }
        server.execute(() -> {
            if (prepared) {
                return;
            }
            ServerLevel level = server.overworld();
            BlockEntity be = level.getBlockEntity(townPos);
            if (!(be instanceof TownInterfaceEntity townInterface)) {
                LOGGER.warn("Showcase setup: no town interface at {}", townPos);
                return;
            }
            Town town = townInterface.getTown();
            if (town == null) {
                LOGGER.warn("Showcase setup: town interface has no town");
                return;
            }
            if (!ShowcasePlatforms.ensure(level, townPos)) {
                LOGGER.warn("Showcase setup: platform interface was not placed at {}", townPos);
            }
            seedAuctionContract(level, town);
            seedVisitHistory(level, town, townPos, townInterface);
            prepared = true;
            LOGGER.info("Showcase setup complete for {}", town.getName());
        });
    }

    private static void seedVisitHistory(ServerLevel level, Town town, BlockPos townPos,
            TownInterfaceEntity townInterface) {
        if (!town.getVisitHistory().isEmpty()) {
            return;
        }
        for (Town other : TownManager.get(level).getAllTowns().values()) {
            if (other.getId().equals(town.getId())) {
                continue;
            }
            town.recordVisit(other.getId(), 3, other.getPosition());
            LOGGER.info("Showcase setup: seeded visit from {} to {}", other.getName(), town.getName());
            townInterface.setChanged();
            level.sendBlockUpdated(townPos, townInterface.getBlockState(), townInterface.getBlockState(),
                    Block.UPDATE_ALL);
            return;
        }
    }

    private static void seedAuctionContract(ServerLevel level, Town town) {
        ContractBoard board = ContractBoard.get(level);
        boolean hasOpenAuction = board.getContracts().stream()
                .anyMatch(c -> c instanceof SellContract sc && !sc.isExpired() && sc.getWinningTownId() == null);
        if (hasOpenAuction) {
            return;
        }
        SellContract contract = new SellContract(
                town.getId(),
                town.getName(),
                3_600_000L,
                Currency.ledgerId(),
                1,
                1.0f);
        board.addContract(contract);
        LOGGER.info("Showcase setup: seeded auction contract {}", contract.getId());
    }

    public static void resetForTests() {
        prepared = false;
    }

    public static String runStep(MinecraftServer server, BlockPos townPos, String step) {
        if (step == null || !step.startsWith("setup:")) {
            return null;
        }
        if (server == null) {
            return "setup without server";
        }
        prepareOnce(server, townPos);
        if (step.equals("setup:trading-on") || step.equals("setup:trading-off")) {
            boolean enabled = step.equals("setup:trading-on");
            server.execute(() -> EconomyConfig.get().tradingEnabled = enabled);
        }
        if (step.equals("setup:trade-stock")) {
            server.execute(() -> seedTradeStock(server, townPos));
        }
        if (step.equals("setup:trade-input")) {
            server.execute(() -> fillTradeInput(server));
        }
        if (step.equals("setup:market-history")) {
            server.execute(() -> seedMarketHistory(server, townPos));
        }
        return null;
    }

    /** Stock for the town to sell, money for it to buy with, and emeralds for the player. */
    private static void seedTradeStock(MinecraftServer server, BlockPos townPos) {
        if (!(server.overworld().getBlockEntity(townPos) instanceof TownInterfaceEntity townInterface)
                || townInterface.getTown() == null) {
            LOGGER.warn("Showcase setup: no town to stock at {}", townPos);
            return;
        }
        Town town = townInterface.getTown();
        town.addResource("wood", 240);
        town.addResource("food", 128);
        town.addResource("iron", 40);
        // A well-filled emerald store, so the player has a sizeable budget
        town.addResource(Currency.ledgerId(), 1500 - town.getResourceCount(Currency.ledgerId()));
        townInterface.setChanged();
        server.getPlayerList().getPlayers()
                .forEach(player -> player.getInventory().add(new ItemStack(Items.EMERALD, 64)));
    }

    private static void fillTradeInput(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(player -> {
            if (player.containerMenu instanceof TradeMenu menu) {
                menu.getInputSlot().set(new ItemStack(Items.BREAD, 32));
                menu.broadcastChanges();
            }
        });
    }

    /** Samples seeded by {@link #seedMarketHistory}: one per 15 real minutes over 10 days. */
    private static final int SEED_SAMPLES = 960;
    private static final long SEED_STEP_TICKS = 15L * HistoryTime.TICKS_PER_MINUTE;

    /**
     * Seeds deterministic graph history for the showcase town: 10 days of samples every 15
     * minutes, so every tier (fine, hourly, daily) is filled. Prices diverge per resource (coal is
     * deliberately flat); stats and stock ramp up with a wobble and end at the town's live values.
     */
    private static void seedMarketHistory(MinecraftServer server, BlockPos townPos) {
        if (!(server.overworld().getBlockEntity(townPos) instanceof TownInterfaceEntity townInterface)
                || townInterface.getTown() == null) {
            LOGGER.warn("Showcase setup: no town for graph history at {}", townPos);
            return;
        }
        Town town = townInterface.getTown();
        UUID townId = town.getId();
        GlobalMarket market = GlobalMarket.get();
        GraphHistory history = GraphHistory.get();

        int samples = SEED_SAMPLES;
        long step = SEED_STEP_TICKS;
        long endTick = Math.max(server.overworld().getGameTime(), (long) samples * step);
        long startTick = endTick - (long) (samples - 1) * step;

        java.util.List<String> listed = TownGraphMetrics.priceResourceIds();
        java.util.Map<String, Float> basePrices = new java.util.HashMap<>();
        java.util.Map<String, Float> liveTownRatio = new java.util.HashMap<>();
        for (String id : listed) {
            float g = Math.max(0.01f, market.getBasePrice(id));
            basePrices.put(id, g);
            float t = TownGraphMetrics.townValue(TownGraphMetrics.PRICE_PREFIX + id, town);
            liveTownRatio.put(id, Float.isFinite(t) && t > 0.0f ? (t / g) : 1.0f);
        }
        java.util.Map<String, Float> liveStats = new java.util.LinkedHashMap<>();
        for (String id : TownGraphMetrics.statIds()) {
            liveStats.put(id, TownGraphMetrics.townValue(id, town));
        }
        java.util.Map<String, Float> liveStock = new java.util.LinkedHashMap<>();
        for (String id : TownGraphMetrics.stockResourceIds()) {
            float held = TownGraphMetrics.townValue(TownGraphMetrics.STOCK_PREFIX + id, town);
            if (held > 0.0f) {
                liveStock.put(id, held);
            }
        }

        history.removeTown(townId);
        java.util.Map<String, Float> finalGlobal = new java.util.HashMap<>(market.getPrices());
        for (int i = 0; i < samples; i++) {
            long tick = startTick + (long) i * step;
            double frac = (double) i / (samples - 1);
            // Curves were tuned for 168 points; keep their shape over the longer seed
            double x = i * 168.0 / samples;
            for (String id : listed) {
                float base = basePrices.getOrDefault(id, 1.0f);
                float endTownRatio = liveTownRatio.getOrDefault(id, 1.0f);
                float gPrice;
                float tPrice;
                switch (id) {
                    case "iron" -> {
                        double wave = 0.14 * Math.sin(x * 0.11) + 0.06 * Math.cos(x * 0.27) + 0.18 * (frac - 0.35);
                        gPrice = Math.max(0.05f, (float) (base * (1.0 + wave)));
                        double townMult = 1.0 + (endTownRatio - 1.0) * (0.45 + 0.55 * frac)
                                + 0.14 * Math.cos(x * 0.085 + 0.7) * (1.0 - 0.85 * Math.pow(frac, 4));
                        tPrice = Math.max(0.05f, (float) (gPrice * townMult));
                    }
                    case "wood" -> {
                        double wave = 0.12 * Math.sin(x * 0.09 + 1.0) - 0.08 * frac;
                        gPrice = Math.max(0.02f, (float) (base * (1.0 + wave)));
                        double townMult = 1.0 + (endTownRatio - 1.0) * (0.5 + 0.5 * frac)
                                - 0.12 * Math.sin(x * 0.14) * (1.0 - 0.85 * Math.pow(frac, 4));
                        tPrice = Math.max(0.02f, (float) (gPrice * townMult));
                    }
                    case "food" -> {
                        double wave = 0.10 * Math.cos(x * 0.13) + 0.12 * frac;
                        gPrice = Math.max(0.02f, (float) (base * (1.0 + wave)));
                        double townMult = 1.0 + (endTownRatio - 1.0) * (0.5 + 0.5 * frac)
                                + 0.11 * Math.sin(x * 0.07) * (1.0 - 0.85 * Math.pow(frac, 4));
                        tPrice = Math.max(0.02f, (float) (gPrice * townMult));
                    }
                    case "coal" -> {
                        // Deliberately flat series to showcase flat-line rendering
                        gPrice = base;
                        tPrice = base;
                    }
                    default -> {
                        int hash = Math.abs(id.hashCode() % 17) + 1;
                        double wave = 0.07 * Math.sin(x * 0.08 + hash);
                        gPrice = Math.max(0.01f, (float) (base * (1.0 + wave)));
                        tPrice = Math.max(0.01f, (float) (gPrice * endTownRatio));
                    }
                }
                history.recordGlobal(TownGraphMetrics.PRICE_PREFIX + id, tick, gPrice);
                history.recordTown(townId, TownGraphMetrics.PRICE_PREFIX + id, tick, tPrice);
                if (i == samples - 1) {
                    finalGlobal.put(id, gPrice);
                }
            }
            int salt = 0;
            for (java.util.Map.Entry<String, Float> stat : liveStats.entrySet()) {
                history.recordTown(townId, stat.getKey(), tick, rampTo(stat.getValue(), x, frac, salt++));
            }
            for (java.util.Map.Entry<String, Float> stock : liveStock.entrySet()) {
                history.recordTown(townId, TownGraphMetrics.STOCK_PREFIX + stock.getKey(), tick,
                        rampTo(stock.getValue(), x, frac, salt++));
            }
        }

        history.setLastSampleTick(endTick);
        history.markDirty();
        market.restore(finalGlobal, market.getVolumes(), java.util.Map.of(), endTick);
        LOGGER.info("Showcase setup: seeded {} graph samples for {}", samples, town.getName());
    }

    /** A rising, wobbling curve that ends exactly at {@code end}. */
    private static float rampTo(float end, double x, double frac, int salt) {
        if (!Float.isFinite(end) || end <= 0.0f) {
            return 0.0f;
        }
        double wobble = 0.12 * Math.sin(x * (0.06 + 0.01 * (salt % 5)) + salt) * (1.0 - Math.pow(frac, 6));
        double level = 0.35 + 0.65 * frac;
        return (float) Math.max(0.0, end * (level + wobble));
    }
}
