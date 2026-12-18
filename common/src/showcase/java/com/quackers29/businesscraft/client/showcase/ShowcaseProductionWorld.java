package com.quackers29.businesscraft.client.showcase;

import com.quackers29.businesscraft.economy.HistoryTime;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.contract.Contract;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.debug.production.ProductionEvent;
import com.quackers29.businesscraft.debug.production.ProductionEventBus;
import com.quackers29.businesscraft.debug.production.ProductionEventListener;
import com.quackers29.businesscraft.debug.production.ProductionEvents;
import com.quackers29.businesscraft.debug.production.ProductionTimeScale;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.entity.TouristEntity;
import com.quackers29.businesscraft.init.CommonModEntityTypes;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Builds the towns of {@link ShowcaseProductionLayout} on a server that has {@code [production]},
 * {@code [research]} and {@code [contracts]} switched on: each town is placed the way a player places a
 * Town Centre, with its chosen biome kit, and then left alone. The time scale
 * ({@link ShowcaseProductionLayout#TIME_SCALE}) is applied in memory at build time; {@code /bc reload}
 * would put the toml values back. The graph clock ({@link HistoryTime#setClockScale}) runs at the same
 * scale, so the Town Centre graphs sample and label time in production hours.
 */
final class ShowcaseProductionWorld implements ProductionEventListener {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/PlayProduction");

    private final List<UUID> ids = new ArrayList<>();
    private final List<BlockPos> positions = new ArrayList<>();
    private int deliveries;
    private int research;
    private int arrivals;
    private boolean finished;

    @Override
    public void onEvent(ProductionEvent event) {
        switch (event.eventType()) {
            case ProductionEvent.CONTRACT_DELIVERED -> deliveries++;
            case ProductionEvent.RESEARCH_COMPLETED -> research++;
            case ProductionEvent.TOURIST_ARRIVAL -> arrivals += event.amount().intValue();
        }
    }

    void verifyNetwork(ServerLevel level, int links) {
        if (finished) return;
        if (deliveries == 0 || research == 0 || arrivals < links) {
            if (level.getGameTime() % 400 == 0) {
                LOGGER.info("PLAY_NETWORK_WAIT visits={} deliveries={} research={}", arrivals, deliveries, research);
            }
            return;
        }
        snapshot(level);
        finished = true;
        ProductionEventBus.remove(this);
        LOGGER.info("PLAY_RAIL_PASS segments={} visits={} deliveries={} research={}", links, arrivals, deliveries, research);
    }

    /** Entity construction needs loader registries. Only run on the isolated network server,
     * before any town starts producing riders. Neither probe entity enters the world. */
    private static void verifyTouristExpiry(ServerLevel level) {
        TouristConfig saved = TouristConfig.get();
        try {
            for (int minutes : new int[] {0, 2}) {
                TouristConfig probe = new TouristConfig();
                probe.expiryMinutes = minutes;
                TouristConfig.use(probe);
                int actual = new TouristEntity(CommonModEntityTypes.TOURIST.get(), level).getExpiryTicks();
                int expected = minutes == 0 ? -1 : 2400;
                if (actual != expected) {
                    throw new IllegalStateException("tourists.touristExpiryMinutes=" + minutes
                            + " expected " + expected + " ticks, got " + actual);
                }
            }
        } finally {
            TouristConfig.use(saved);
        }
        LOGGER.info("PLAY_EXPIRY_PASS minutes=0,2 ticks=-1,2400");
    }

    /** Places every town at height {@code surface}. Returns the summary for the ready file. */
    String build(ServerLevel level, int surface, ProductionRailPlan plan) {
        if (!ProductionConfig.get().enabled || !ResearchConfig.get().enabled || !ContractConfig.get().enabled) {
            throw new IllegalStateException("[production], [research] and [contracts] must be enabled in "
                    + "businesscraft.toml; start this world with: bash tools/showcase-play.sh start --production");
        }
        if (plan != null) verifyTouristExpiry(level);
        ShowcaseTownNames.reset();
        ProductionTimeScale.apply(ShowcaseProductionLayout.TIME_SCALE);
        // Graphs keep pace with the economy: a graph hour is one production hour.
        HistoryTime.setClockScale(Math.round(ShowcaseProductionLayout.TIME_SCALE));
        for (ShowcaseProductionLayout.TownSpec spec : ShowcaseProductionLayout.TOWNS) {
            BiomeRegistry.BiomeKit kit = BiomeRegistry.findExactKit(spec.biome(), spec.kit());
            if (kit == null) {
                throw new IllegalStateException("kits.csv has no kit named " + spec.kit() + " for " + spec.biome());
            }
            int index = positions.size();
            BlockPos pos = plan == null ? new BlockPos(spec.dx(), surface, spec.dz())
                    : new BlockPos(plan.x(index), surface, plan.z(index));
            if (plan != null) {
                level.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, true);
            }
            positions.add(pos);
            ids.add(MultiplayerSmokeServer.placeTown(level, pos, spec.name(), kit));
        }
        Map<String, String> run = new LinkedHashMap<>(ProductionTimeScale.Settings.current().describe());
        run.put("time_scale", Double.toString(ShowcaseProductionLayout.TIME_SCALE));
        run.put("graph_clock_scale", Long.toString(HistoryTime.clockScale()));
        run.put("spacing", Integer.toString(plan == null ? ShowcaseProductionLayout.SPACING : plan.spacing()));
        if (plan != null) {
            plan.describe(run);
        }
        run.put("source", "live");
        ProductionEvents.runInfo(run);
        StringBuilder detail = new StringBuilder("production=on research=on contracts=on towns=").append(ids.size())
                .append(" time_scale=").append(ShowcaseProductionLayout.TIME_SCALE);
        for (int i = 0; i < ids.size(); i++) {
            ShowcaseProductionLayout.TownSpec spec = ShowcaseProductionLayout.TOWNS.get(i);
            Town town = TownManager.get(level).getTown(ids.get(i));
            if (town == null) {
                throw new IllegalStateException("town " + spec.name() + " was not registered");
            }
            if (!spec.kit().equals(town.getBiomeVariant())) {
                throw new IllegalStateException(spec.name() + " got kit " + town.getBiomeVariant()
                        + " instead of " + spec.kit());
            }
            // The flat world is all one biome: each town takes the land the plan gives it
            town.setBiome(spec.biome());
            town.getUpgrades().refreshModifiers();
            ShowcasePlayServer.placeSign(level, positions.get(i).offset(ShowcaseProductionLayout.SIGN_DX, 0,
                    ShowcaseProductionLayout.SIGN_DZ), 0, spec.sign());
            LOGGER.info("PRODUCTION_TOWN {}", describe(town));
        }
        for (BlockPos pos : positions) {
            TownInterfaceEntity entity = MultiplayerSmokeServer.townEntity(level, pos);
            entity.setChanged();
        }
        snapshot(level);
        if (plan != null) {
            ProductionEventBus.add(this);
            return detail + " " + ShowcasePlayServer.buildNetwork(level, plan, positions, ids);
        }
        return detail + " layout=" + ShowcaseProductionLayout.summary();
    }

    private static String describe(Town town) {
        StringBuilder out = new StringBuilder(town.getName()).append(" kit=").append(town.getBiomeVariant())
                .append(" pop=").append(town.getPopulation())
                .append(" happiness=").append(Math.round(town.getHappiness()))
                .append(" border=").append(town.getBoundaryRadius())
                .append(" wu=").append(town.getWorkUnits()).append(" nodes=")
                .append(town.getUpgrades().getUpgradeLevels());
        for (ResourceType type : ResourceRegistry.getAll()) {
            out.append(' ').append(type.getId()).append('=').append(Math.round(town.getStock(type.getId())))
                    .append('/').append(Math.round(town.getStorageCap(type.getId())));
        }
        return out.toString();
    }

    private void snapshot(ServerLevel level) {
        for (UUID id : ids) {
            Town town = TownManager.get(level).getTown(id);
            if (town != null) {
                ProductionEvents.snapshot(town);
            }
        }
        ProductionEvents.market();
    }

    /**
     * Once per in-game hour: a snapshot row per town and the market prices into the event log (the
     * report's time series), and one {@code PRODUCTION_STATUS} line in the server log.
     */
    void report(ServerLevel level) {
        snapshot(level);
        int contracts = 0;
        for (Contract contract : ContractBoard.get(level).getContracts()) {
            if (!contract.isExpired() && !contract.isCompleted()) {
                contracts++;
            }
        }
        StringBuilder out = new StringBuilder("contracts=").append(contracts).append(' ');
        for (UUID id : ids) {
            Town town = TownManager.get(level).getTown(id);
            if (town != null) {
                out.append(describe(town)).append(" research=").append(town.getUpgrades().getCurrentResearchNode())
                        .append("; ");
            }
        }
        LOGGER.info("PRODUCTION_STATUS {}", out);
    }
}
