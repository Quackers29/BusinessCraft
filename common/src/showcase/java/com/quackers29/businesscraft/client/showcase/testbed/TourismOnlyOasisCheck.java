package com.quackers29.businesscraft.client.showcase.testbed;

import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.client.showcase.Showcase;
import com.quackers29.businesscraft.client.showcase.ShowcasePlatforms;
import com.quackers29.businesscraft.client.showcase.ShowcaseWorldBuild;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.init.CommonModBlocks;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tourism with production switched off: founds an Oasis Settlement from the bundled desert kit
 * (starting population 5), gives it platforms, fast-forwards the town until the tourism recipe
 * yields a tourist and waits for the platform to spawn it. Production is restored afterwards.
 */
public final class TourismOnlyOasisCheck implements ShowcaseTestbedCheck {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/Showcase");
    private static final String BIOME = "minecraft:desert";
    private static final String VARIANT = "Oasis Settlement";
    private static final int STARTING_POPULATION = 5;
    /** Two bundled tourism cycles: well past the first tourist at pace 1.0. */
    private static final int MAX_FAST_FORWARD_TICKS = 8000;
    private static final int SPAWN_TIMEOUT_TICKS = 300;

    private int ticks;
    private boolean pass;
    private boolean productionBefore;
    private volatile boolean setupDone;
    private volatile long touristCount;
    private UUID townId;
    private BlockPos townPos = BlockPos.ZERO;
    private int startPopulation;
    private int fastForwardTicks;
    private int pendingAfterFastForward;
    private long stockAfterFastForward;
    private volatile String error;
    private UUID playerId;
    private volatile Vec3 playerBefore;
    private float yawBefore;
    private float pitchBefore;
    private GameType modeBefore;

    @Override
    public String name() {
        return "tourism-oasis";
    }

    @Override
    public void begin(Minecraft minecraft, ShowcaseTestbedContext context) {
        ticks = 0;
        pass = false;
        setupDone = false;
        touristCount = 0;
        townId = null;
        error = null;
        productionBefore = ProductionConfig.get().enabled;
        ProductionConfig.get().enabled = false;
        // Clear of towns A and B, which sit on the x axis
        townPos = context.townAPos().offset(0, 0, -3 * Math.max(16, context.requiredCentreDistance()));
        Showcase.setActiveTownBlockPos(townPos);
    }

    @Override
    public boolean tick(Minecraft minecraft, ShowcaseTestbedContext context) {
        ticks++;
        if (minecraft.getSingleplayerServer() == null || minecraft.player == null) {
            return false;
        }
        if (ticks == 1) {
            playerId = minecraft.player.getUUID();
            minecraft.getSingleplayerServer().execute(() -> setup(minecraft));
            return false;
        }
        if (error == null && setupDone && ticks % 10 == 0) {
            minecraft.getSingleplayerServer().execute(() -> {
                Town town = TownManager.get(minecraft.getSingleplayerServer().overworld()).getTown(townId);
                if (town != null) {
                    touristCount = town.getTouristCount();
                }
            });
        }
        // Leave a moment after the first spawn so the tourist is on screen for the shot
        if (touristCount > 0 && ticks % 40 == 0) {
            pass = true;
            return finish(minecraft);
        }
        if (error != null || ticks >= SPAWN_TIMEOUT_TICKS) {
            if (error == null) {
                error = setupDone ? "no tourist spawned on the platform" : "setup did not finish";
            }
            return finish(minecraft);
        }
        return false;
    }

    private boolean finish(Minecraft minecraft) {
        ProductionConfig.get().enabled = productionBefore;
        Screenshot.grab(minecraft.gameDirectory, "showcase_testbed_tourism_oasis.png",
                minecraft.getMainRenderTarget(), message ->
                        LOGGER.info("Testbed tourism oasis shot: {}", message.getString()));
        minecraft.getSingleplayerServer().execute(() -> restorePlayer(minecraft));
        return true;
    }

    /** Later checks expect the player where the two-town setup left them. */
    private void restorePlayer(Minecraft minecraft) {
        ServerPlayer player = minecraft.getSingleplayerServer().getPlayerList().getPlayer(playerId);
        if (player != null && playerBefore != null) {
            player.setGameMode(modeBefore);
            player.teleportTo(minecraft.getSingleplayerServer().overworld(),
                    playerBefore.x, playerBefore.y, playerBefore.z, yawBefore, pitchBefore);
        }
    }

    private void setup(Minecraft minecraft) {
        ServerLevel level = minecraft.getSingleplayerServer().overworld();
        ServerPlayer player = minecraft.getSingleplayerServer().getPlayerList().getPlayer(playerId);
        BiomeRegistry.BiomeKit kit = BiomeRegistry.findExactKit(BIOME, VARIANT);
        if (player == null || kit == null) {
            error = player == null ? "player missing" : "biomes.csv has no " + VARIANT + " for " + BIOME;
            return;
        }
        yawBefore = player.getYRot();
        pitchBefore = player.getXRot();
        modeBefore = player.gameMode.getGameModeForPlayer();
        playerBefore = player.position();
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, townPos.getX() + 5.5, townPos.getY() + 7, townPos.getZ() + 17.5, 180f, 28f);
        ShowcaseWorldBuild.preparePad(level, townPos);

        // Built directly so the superflat biome does not decide which kit the town gets
        Town town = new Town(UUID.randomUUID(), townPos, "Oasis");
        town.setBiome(BIOME);
        town.setBiomeVariant(kit.variantName);
        TownManager.applyStartingKit(town, kit);
        TownManager.get(level).addExistingTown(town);
        townId = town.getId();
        level.setBlock(townPos, CommonModBlocks.TOWN_INTERFACE_BLOCK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(townPos) instanceof TownInterfaceEntity centre)) {
            error = "town centre block entity missing";
            return;
        }
        centre.setTownId(townId);
        if (!ShowcasePlatforms.ensure(level, townPos)) {
            error = "could not place a platform";
            return;
        }
        // Tourists need open ground to stand on, so lift the rails the kiosk dressing lays
        clearRails(level);

        startPopulation = (int) town.getPopulation();
        if (startPopulation != STARTING_POPULATION || !town.canSpawnTourists()) {
            error = "Oasis should start able to spawn tourists with population " + STARTING_POPULATION
                    + ", has " + startPopulation;
            return;
        }
        while (town.getPendingTouristSpawns() == 0 && town.getTouristCount() == 0
                && fastForwardTicks < MAX_FAST_FORWARD_TICKS) {
            town.tick();
            fastForwardTicks++;
        }
        pendingAfterFastForward = town.getPendingTouristSpawns();
        stockAfterFastForward = town.getResourceCount("food") + town.getResourceCount("wood");
        if (pendingAfterFastForward == 0 && town.getTouristCount() == 0) {
            error = "tourism recipe produced no tourist with production off";
            return;
        }
        if (stockAfterFastForward != 0) {
            error = "production off, but the town holds food or wood: " + stockAfterFastForward;
            return;
        }
        setupDone = true;
    }

    private void clearRails(ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(townPos.offset(-1, 0, -10), townPos.offset(12, 0, 10))) {
            if (level.getBlockState(pos).is(Blocks.RAIL)) {
                level.removeBlock(pos, false);
            }
        }
    }

    @Override
    public boolean passed() {
        return pass;
    }

    @Override
    public Map<String, Object> details() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("townId", townId != null ? townId.toString() : null);
        d.put("startPopulation", startPopulation);
        d.put("fastForwardTicks", fastForwardTicks);
        d.put("pendingAfterFastForward", pendingAfterFastForward);
        d.put("foodAndWood", stockAfterFastForward);
        d.put("touristsSpawned", touristCount);
        d.put("screenshot", "showcase_testbed_tourism_oasis.png");
        if (error != null) {
            d.put("error", error);
        }
        return d;
    }

    @Override
    public String failureMessage() {
        return error;
    }
}
