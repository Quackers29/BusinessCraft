package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.testutil.StatefulWalk;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

import static com.quackers29.businesscraft.testutil.StatefulWalk.expect;

/** A tiny mill with a three-second cycle. Independent books count completed cycles, never float deltas. */
final class ProductionWalk implements StatefulWalk.Machine {
    private static final int CAP = 8;
    private final Map<String, Integer> transitions;
    private final Consumer<CompoundTag> beforeRead;
    private Town town = new Town(new UUID(0, 27), new BlockPos(0, 64, 0), "Mill");
    private long netWood, netPlanks, cycles;
    private int elapsed;

    ProductionWalk(Map<String, Integer> transitions, Consumer<CompoundTag> beforeRead) {
        this.transitions = transitions;
        this.beforeRead = beforeRead;
        town.getUpgrades().addFlatModifier("storage_cap_all", CAP);
        town.getUpgrades().addFlatModifier("walk_mill", 1f);
    }

    private long wood() { return netWood - cycles / 2; }
    private long planks() { return netPlanks + cycles * 3 / 2; }

    private String phase() {
        if (wood() == 0) return elapsed == 0 ? "empty" : "short";
        if (planks() > CAP - 2) return elapsed == 0 ? "full" : "blocked";
        if (elapsed > 0) return "partial";
        return cycles % 2 == 1 ? "carry" : "ready";
    }

    @Override public String choose(Random random) {
        return switch (random.nextInt(16)) {
            case 0, 1 -> "reload";
            case 2, 3 -> "supply";
            case 4 -> "withdraw";
            case 5 -> "fill";
            case 6, 7 -> "drain";
            default -> "step";
        };
    }

    @Override public void apply(String action) {
        String before = phase();
        switch (action) {
            case "supply" -> changeWood(Math.min(2, CAP - wood()));
            case "withdraw" -> changeWood(-wood());
            case "fill" -> changePlanks(CAP - planks());
            case "drain" -> changePlanks(-Math.min(3, planks()));
            case "step" -> {
                // No material discards work. No output space preserves it. A cycle needs both.
                if (wood() == 0) elapsed = 0;
                else if (planks() <= CAP - 2 && ++elapsed == 3) {
                    cycles++;
                    elapsed = 0;
                }
                for (int tick = 0; tick < 20; tick++) town.getProduction().tick();
            }
            case "reload" -> {
                CompoundTag tag = TownCodec.write(town);
                beforeRead.accept(tag);
                town = TownCodec.read(tag);
            }
            default -> throw new IllegalArgumentException("Unknown mill action " + action);
        }
        transitions.merge(before + "." + action + "." + phase(), 1, Integer::sum);
    }

    private void changeWood(long delta) {
        netWood += delta;
        town.addResource("wood", delta);
    }

    private void changePlanks(long delta) {
        netPlanks += delta;
        town.addResource("planks", delta);
    }

    @Override public void check() {
        expect("mill.input", wood(), town.getResourceCount("wood"));
        expect("mill.output", planks(), town.getResourceCount("planks"));
        expect("mill.capacity", (float) CAP, town.getStorageCap("planks"));
        var production = town.getProduction();
        var remainders = production.getRecipeCarry();
        double half = (cycles % 2) * 0.5;
        expect("mill.inputCarry", half, remainders.getOrDefault("walk_mill|in|wood", 0.0));
        expect("mill.outputCarry", half, remainders.getOrDefault("walk_mill|out|planks", 0.0));
        double seconds = 60.0 * production.getRecipeProgress().getOrDefault("walk_mill", 0f);
        expect("mill.finiteProgress", true, Double.isFinite(seconds));
        expect("mill.progress", elapsed * 1_000L, Math.round(seconds * 1_000));
    }
}
