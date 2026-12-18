package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.contract.Contract;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.data.ContractSavedData;
import com.quackers29.businesscraft.data.codec.ContractCodec;
import com.quackers29.businesscraft.data.codec.MarketCodec;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.GraphHistory;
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
 * new {@link Town} and put in its place; the contract board goes through {@link ContractSavedData} into a
 * fresh board, and the global market and price history through {@link MarketCodec}. The run carries on
 * with the copies. The check fails when anything read back differs from what was saved; whatever is
 * deliberately not saved (a partial production step) shows up afterwards as a difference against a run
 * without the reload.
 */
final class SimReload {
    private SimReload() {
    }

    /** The check, and the board the run carries on with. */
    record Reloaded(ProductionReport.Check check, ContractBoard board) {
    }

    static Reloaded saveAndReload(TownManager manager, List<Town> towns, ContractBoard board) {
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
        ContractBoard reloaded = reloadContracts(manager, towns, board, violations);
        reloadMarket(violations);
        return new Reloaded(ProductionReport.Check.of("save_reload_roundtrip", violations,
                "every town, contract and market price read back from its save exactly as it was"), reloaded);
    }

    private static ContractBoard reloadContracts(TownManager manager, List<Town> towns, ContractBoard board,
            List<String> violations) {
        ContractSavedData saved = ContractSavedData.create();
        saved.getContracts().addAll(board.getContracts());
        ContractSavedData loaded = ContractSavedData.load(saved.save(new CompoundTag()));
        List<Contract> before = board.getContracts();
        List<Contract> after = loaded.getContracts();
        if (before.size() != after.size()) {
            violations.add("contracts: " + before.size() + " saved, " + after.size() + " read back");
        }
        for (int i = 0; i < Math.min(before.size(), after.size()); i++) {
            CompoundTag a = ContractCodec.write(before.get(i));
            CompoundTag b = ContractCodec.write(after.get(i));
            if (!a.equals(b)) {
                violations.add("contract " + before.get(i).getId() + ": " + a + " -> " + b);
            }
        }
        ContractBoard fresh = ContractBoard.headless(id -> manager.getTown(id), after);
        manager.attachHeadlessContracts(fresh);
        Set<String> resources = new TreeSet<>();
        for (Contract contract : before) {
            if (contract instanceof com.quackers29.businesscraft.contract.SellContract sc) {
                resources.add(sc.getResourceId());
            }
        }
        for (Town town : towns) {
            for (String resource : resources) {
                long a = board.getInTransitResourceCount(town.getId(), resource);
                long b = fresh.getInTransitResourceCount(town.getId(), resource);
                if (a != b) {
                    violations.add(town.getName() + " in transit " + resource + ": " + a + " -> " + b);
                }
            }
        }
        return fresh;
    }

    private static void reloadMarket(List<String> violations) {
        CompoundTag saved = new CompoundTag();
        MarketCodec.write(GlobalMarket.get(), GraphHistory.get(), saved);
        GlobalMarket.get().reset();
        GraphHistory.get().reset();
        MarketCodec.read(GlobalMarket.get(), GraphHistory.get(), saved);
        CompoundTag readBack = new CompoundTag();
        MarketCodec.write(GlobalMarket.get(), GraphHistory.get(), readBack);
        for (String key : new TreeSet<>(saved.getAllKeys())) {
            if (!java.util.Objects.equals(saved.get(key), readBack.get(key))) {
                violations.add("market " + key + ": " + saved.get(key) + " -> " + readBack.get(key));
            }
        }
    }

    /** Everything about a town the simulation depends on, as text. */
    static Map<String, String> state(Town town) {
        Map<String, String> out = new TreeMap<>(ProductionEvents.snapshotDetails(town));
        out.put("name", town.getName());
        out.put("tourists_active", Long.toString(town.getTouristCount()));
        out.put("tourists_pending", Integer.toString(town.getPendingTouristSpawns()));
        out.put("arrivals", Long.toString(town.getTotalTouristsArrived()));
        out.put("visitor_distance", Double.toString(town.getTotalTouristDistance()));
        out.put("position", town.getPosition().toShortString());
        out.put("stock", new TreeMap<>(town.getAllResources()).toString());
        out.put("escrow_all", new TreeMap<>(town.getEscrowedResources()).toString());
        out.put("research_progress", Float.toString(town.getUpgrades().getResearchProgress()));
        out.put("recipe_progress", new TreeMap<>(town.getProduction().getRecipeProgress()).toString());
        out.put("biome", String.valueOf(town.getBiome()));
        out.put("unsold_in_row", town.getContracts().getUnsoldInRow().toString());
        out.put("relist_paused_until", town.getContracts().getRelistPausedUntil().toString());
        return out;
    }
}
