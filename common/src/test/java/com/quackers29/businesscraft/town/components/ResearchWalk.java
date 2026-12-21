package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.testutil.StatefulWalk;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

import static com.quackers29.businesscraft.testutil.StatefulWalk.expect;

/** One prerequisite and three storage expansions. Only an idle town submits a research choice. */
final class ResearchWalk implements StatefulWalk.Machine {
    private final Consumer<String> record;
    private final Consumer<CompoundTag> beforeRead;
    private Town town;
    private boolean educated;
    private int level, elapsed, residents;
    private long wood, planks;
    private String project;

    ResearchWalk(Consumer<String> record, Consumer<CompoundTag> beforeRead) {
        this.record = record;
        this.beforeRead = beforeRead;
        found();
    }

    private void found() {
        town = new Town(new UUID(0, 94), new BlockPos(0, 64, 0), "Academy");
        residents = 1;
        town.setPopulation(residents);
        educated = false;
        level = elapsed = 0;
        wood = planks = 0;
        project = null;
    }

    private String phase() {
        if (project != null) return educated ? "building" + (level + 1) : "studying";
        if (!educated) return residents >= 2 && wood >= 2 ? "ready" : "locked";
        return "level" + level;
    }

    @Override public String choose(Random random) {
        if (random.nextInt(7) == 0) return "reload";
        if (project != null) return random.nextInt(8) == 0 ? "move" : "step";
        if (level == 3 && random.nextBoolean()) return "found";
        return switch (random.nextInt(10)) {
            case 0 -> "withdraw";
            case 1, 2 -> "move";
            case 3, 4, 5 -> "supply";
            case 6 -> "storage";
            case 7 -> "school";
            default -> educated ? "storage" : "school";
        };
    }

    @Override public void apply(String action) {
        String before = phase();
        switch (action) {
            case "found" -> {
                if (level == 3) found();
            }
            case "move" -> {
                residents = residents == 1 ? 3 : 1;
                town.setPopulation(residents);
            }
            case "supply" -> {
                wood += 3;
                planks += 4;
                town.addResource("wood", 3);
                town.addResource("planks", 4);
            }
            case "withdraw" -> {
                town.addResource("wood", -wood);
                wood = 0;
            }
            case "school", "storage" -> {
                if (project != null) break;
                town.getUpgrades().startResearch(action);
                if (action.equals("school")) {
                    if (!educated && wood >= 2 && residents >= 2) {
                        wood -= 2;
                        project = action;
                    }
                } else {
                    int timber = 1 << level;
                    if (educated && level < 3 && wood >= timber && planks >= 2 * timber) {
                        wood -= timber;
                        planks -= 2L * timber;
                        project = action;
                    }
                }
            }
            case "step" -> {
                if (project == null) break;
                for (int tick = 0; tick < 20; tick++) town.getUpgrades().tick();
                if (++elapsed == (3 << level)) {
                    if (educated) level++;
                    else educated = true;
                    elapsed = 0;
                    project = null;
                }
            }
            case "reload" -> {
                CompoundTag saved = TownCodec.write(town);
                beforeRead.accept(saved);
                town = TownCodec.read(saved);
            }
            default -> throw new IllegalArgumentException("Unknown research action " + action);
        }
        record.accept(before + "." + action + "." + phase());
    }

    @Override public void check() {
        var actual = town.getUpgrades();
        expect("research.wood", wood, town.getResourceCount("wood"));
        expect("research.planks", planks, town.getResourceCount("planks"));
        expect("research.requirement", (long) residents, town.getPopulation());
        expect("research.active", project, actual.getCurrentResearchNode());
        expect("research.school", educated ? 1 : 0, actual.getUpgradeLevel("school"));
        expect("research.level", level, actual.getUpgradeLevel("storage"));
        expect("research.capacity", (float) (5 * ((1 << level) - 1)), town.getStorageCap("planks"));
        float minutes = actual.getResearchProgress();
        expect("research.finiteProgress", true, Float.isFinite(minutes));
        expect("research.progress", 1000 * elapsed, Math.round(60_000 * minutes));
    }
}
