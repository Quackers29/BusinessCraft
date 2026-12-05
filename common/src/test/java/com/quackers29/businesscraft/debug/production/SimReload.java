package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * A server restart in the middle of a run: every town is written with {@link TownCodec}, read back into a
 * new {@link Town} and put in its place, and the run carries on with the copies. The check fails when a
 * copy differs from the town it was saved from; whatever is deliberately not saved (a partial production
 * step) shows up afterwards as a difference against a run without the reload.
 */
final class SimReload {
    private SimReload() {
    }

    static ProductionReport.Check saveAndReload(TownManager manager, List<Town> towns) {
        List<String> violations = new ArrayList<>();
        for (int i = 0; i < towns.size(); i++) {
            Town original = towns.get(i);
            CompoundTag tag = TownCodec.write(original);
            Town copy = TownCodec.read(tag);
            Map<String, String> before = state(original);
            // In the manager first, as after a restart: border checks look up the neighbours through it.
            manager.addExistingTown(copy);
            towns.set(i, copy);
            Map<String, String> after = state(copy);
            Set<String> keys = new TreeSet<>(before.keySet());
            keys.addAll(after.keySet());
            for (String key : keys) {
                String a = before.getOrDefault(key, "");
                String b = after.getOrDefault(key, "");
                if (!a.equals(b)) {
                    violations.add(original.getName() + " " + key + ": " + a + " -> " + b);
                }
            }
        }
        return ProductionReport.Check.of("save_reload_roundtrip", violations,
                "every town read back from its save exactly as it was");
    }

    /** Everything about a town the simulation depends on, as text. */
    static Map<String, String> state(Town town) {
        Map<String, String> out = new TreeMap<>(ProductionEvents.snapshotDetails(town));
        out.put("name", town.getName());
        out.put("position", town.getPosition().toShortString());
        out.put("stock", new TreeMap<>(town.getAllResources()).toString());
        out.put("escrow_all", new TreeMap<>(town.getEscrowedResources()).toString());
        out.put("research_progress", Float.toString(town.getUpgrades().getResearchProgress()));
        out.put("recipe_progress", new TreeMap<>(town.getProduction().getRecipeProgress()).toString());
        out.put("biome", String.valueOf(town.getBiome()));
        return out;
    }
}
