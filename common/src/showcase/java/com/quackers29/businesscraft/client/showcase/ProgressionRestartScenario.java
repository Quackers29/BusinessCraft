package com.quackers29.businesscraft.client.showcase;

import com.google.gson.Gson;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Three real boots. The smoke server normally pauses all towns. Advance one or both by one
 * Town.tick per world tick, stopping one at 80 ticks and its control at 120. Neither this code
 * nor the launcher serialises a town. The ordinary server stop and startup own that boundary.
 */
final class ProgressionRestartScenario {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/ProgressionRestart");
    private static final String PHASE = System.getProperty("businesscraft.progressionRestart");
    private static final UUID BOOT = UUID.randomUUID();
    private static final String MILL = "lab_mill", PROJECT = "lab_store";
    private static final String CONTROL = "Control", INTERRUPTED = "Interrupted";
    private static int frame = -40;
    private static boolean stopping;
    private static Town control, interrupted;

    private ProgressionRestartScenario() {}

    static boolean active() { return PHASE != null; }

    static void tick(ServerLevel level) {
        if (stopping || ++frame < 0) return;
        try {
            if (frame == 0) {
                if (PHASE.equals("seed")) {
                    if (!TownManager.get(level).getAllTowns().isEmpty()) {
                        throw new IllegalStateException("expected a fresh template");
                    }
                    control = place(level, CONTROL, 0);
                    interrupted = place(level, INTERRUPTED, 160);
                    observe(level, "start");
                    control.getUpgrades().startResearch(PROJECT);
                    interrupted.getUpgrades().startResearch(PROJECT);
                    observe(level, "charged");
                } else {
                    control = find(level, CONTROL);
                    interrupted = find(level, INTERRUPTED);
                    observe(level, "loaded");
                }
                return;
            }
            switch (PHASE) {
                case "seed" -> {
                    control.tick();
                    if (frame <= 80) interrupted.tick();
                    if (frame < 120) return;
                }
                case "resume" -> {
                    interrupted.tick();
                    if (frame < 40) return;
                }
                case "audit" -> {
                    if (frame < 40) return;
                }
                default -> throw new IllegalStateException("unexpected phase " + PHASE);
            }
            observe(level, "end");
        } catch (RuntimeException error) {
            LOGGER.error("PROGRESSION_FAIL {}", error.toString(), error);
        }
        stopping = true;
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "stop");
    }

    private static Town place(ServerLevel level, String name, int x) {
        var kit = BiomeRegistry.findByName("Restart Lab");
        if (kit == null) throw new IllegalStateException("missing lab kit");
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, 0);
        var id = MultiplayerSmokeServer.placeTown(level, new BlockPos(x, y, 0), name, kit);
        return TownManager.get(level).getTown(id);
    }

    private static Town find(ServerLevel level, String name) {
        var towns = TownManager.get(level).getAllTowns().values().stream()
                .filter(t -> name.equals(t.getName())).toList();
        if (towns.size() != 1) throw new IllegalStateException(towns.size() + " towns named " + name);
        return towns.get(0);
    }

    private static void observe(ServerLevel level, String point) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("loader", PlatformAccess.platform.getPlatformName());
        snapshot.put("phase", PHASE);
        snapshot.put("point", point);
        snapshot.put("frame", frame);
        snapshot.put("boot", BOOT.toString());
        snapshot.put("count", TownManager.get(level).getAllTowns().size());
        snapshot.put("control", state(level, control));
        snapshot.put("interrupted", state(level, interrupted));
        LOGGER.info("PROGRESSION_STATE {}", new Gson().toJson(snapshot));
    }

    private static Map<String, Object> state(ServerLevel level, Town town) {
        var production = town.getProduction();
        var upgrades = town.getUpgrades();
        var carry = production.getRecipeCarry();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", town.getId().toString());
        level.getChunkAt(town.getPosition());
        row.put("linked", level.getBlockEntity(town.getPosition()) instanceof TownInterfaceEntity centre
                && centre.getTown() == town);
        row.put("wood", town.getResourceCount("wood"));
        row.put("planks", town.getResourceCount("planks"));
        row.put("woodCarry", carry.getOrDefault(MILL + "|in|wood", 0.0));
        row.put("planksCarry", carry.getOrDefault(MILL + "|out|planks", 0.0));
        row.put("millSeconds", 60 * production.getRecipeProgress().getOrDefault(MILL, 0f));
        row.put("project", upgrades.getCurrentResearchNode() == null ? "" : upgrades.getCurrentResearchNode());
        row.put("researchSeconds", 60 * upgrades.getResearchProgress());
        row.put("level", upgrades.getUpgradeLevel(PROJECT));
        row.put("capacity", town.getStorageCap("planks"));
        return row;
    }
}
