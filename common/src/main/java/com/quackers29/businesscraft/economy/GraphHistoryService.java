package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Server bridge: samples graph history from the overworld tick and notifies open graph screens. */
public final class GraphHistoryService {
    private static volatile BiConsumer<MinecraftServer, Long> sampleListener;

    private GraphHistoryService() {
    }

    /** Installs a listener run on the server thread after each new sample. */
    public static void setSampleListener(BiConsumer<MinecraftServer, Long> listener) {
        sampleListener = listener;
    }

    /** Called every overworld tick from {@link TownManager#tick()}. */
    public static void tick(ServerLevel overworld, long gameTime) {
        if (overworld == null) {
            return;
        }
        GraphHistory history = GraphHistory.get();
        if (!GraphHistorySampler.isDue(history.getLastSampleTick(), gameTime, GraphHistorySampler.intervalTicks())) {
            return;
        }
        boolean sampled = GraphHistorySampler.sample(history, gameTime, allTowns(), GraphHistorySampler.intervalTicks());
        BiConsumer<MinecraftServer, Long> listener = sampleListener;
        MinecraftServer server = overworld.getServer();
        if (sampled && listener != null && server != null) {
            listener.accept(server, gameTime);
        }
    }

    /** Every loaded town across dimensions, by id. */
    public static Map<UUID, Town> allTowns() {
        Map<UUID, Town> towns = new LinkedHashMap<>();
        for (TownManager manager : TownManager.getAllInstances()) {
            towns.putAll(manager.getAllTowns());
        }
        return towns;
    }
}
