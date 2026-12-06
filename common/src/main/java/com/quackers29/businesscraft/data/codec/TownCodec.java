package com.quackers29.businesscraft.data.codec;

import com.quackers29.businesscraft.api.ITownDataProvider.VisitHistoryRecord;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.components.TownContractComponent;
import com.quackers29.businesscraft.town.components.TownEconomyComponent;
import com.quackers29.businesscraft.town.components.TownProductionComponent;
import com.quackers29.businesscraft.town.components.TownResources;
import com.quackers29.businesscraft.town.components.TownUpgradeComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;

/** NBT form of a town and its components. */
public final class TownCodec {
    private TownCodec() {
    }

    public static CompoundTag write(Town town) {
        CompoundTag tag = new CompoundTag();
        write(town, tag);
        return tag;
    }

    public static void write(Town town, CompoundTag tag) {
        Town.SavedState state = town.captureState();
        BlockPos position = town.getPosition();
        tag.putUUID("id", town.getId());
        tag.putString("name", town.getName());
        tag.putInt("posX", position.getX());
        tag.putInt("posY", position.getY());
        tag.putInt("posZ", position.getZ());
        tag.putInt("touristCount", state.touristCount());
        tag.putString("biome", state.biome());
        tag.putString("biomeVariant", state.biomeVariant());
        tag.putFloat("happiness", state.happiness());
        tag.putFloat("visitorCheer", state.visitorCheer());
        tag.putLong("workUnits", state.workUnits());
        tag.putLong("totalTouristsArrived", state.totalTouristsArrived());
        tag.putDouble("totalTouristDistance", state.totalTouristDistance());

        CompoundTag visitors = new CompoundTag();
        state.visitors().forEach((visitor, count) -> visitors.putLong(visitor.toString(), count));
        tag.put("visitors", visitors);

        CompoundTag economy = new CompoundTag();
        writeEconomy(town.getEconomy(), economy);
        tag.put("economy", economy);
        CompoundTag production = new CompoundTag();
        writeProduction(town.getProduction(), production);
        tag.put("production", production);
        CompoundTag upgrades = new CompoundTag();
        writeUpgrades(town.getUpgrades(), upgrades);
        tag.put("upgrades", upgrades);
        PlatformCodec.writeList(town.getPlatformManager(), tag);
        CompoundTag contracts = new CompoundTag();
        writeContracts(town.getContracts(), contracts);
        tag.put("contracts", contracts);

        tag.putInt("pendingTouristSpawns", state.pendingTouristSpawns());
        tag.putBoolean("touristSpawningEnabled", state.touristSpawningEnabled());

        if (!state.visitHistory().isEmpty()) {
            tag.put("visitHistory", writeHistory(state.visitHistory()));
        }
        tag.put("paymentBoard", town.getPaymentBoard().toNBT());
        if (!state.wantedResources().isEmpty()) {
            tag.put("wantedResources", writeAmounts(state.wantedResources()));
        }
        if (!state.escrowedResources().isEmpty()) {
            tag.put("escrowedResources", writeAmounts(state.escrowedResources()));
        }
    }

    public static Town read(CompoundTag tag) {
        Map<UUID, Long> visitors = new HashMap<>();
        CompoundTag visitorsTag = tag.getCompound("visitors");
        for (String key : visitorsTag.getAllKeys()) {
            visitors.put(UUID.fromString(key), visitorsTag.getLong(key));
        }
        Town.SavedState state = new Town.SavedState(
                tag.getInt("touristCount"),
                tag.getLong("totalTouristsArrived"),
                tag.getDouble("totalTouristDistance"),
                tag.contains("biome") ? tag.getString("biome") : "Unknown",
                tag.contains("biomeVariant") ? tag.getString("biomeVariant") : "Unknown",
                tag.getLong("workUnits"),
                tag.contains("happiness") ? tag.getFloat("happiness") : Town.DEFAULT_HAPPINESS,
                tag.getFloat("visitorCheer"),
                tag.getInt("pendingTouristSpawns"),
                !tag.contains("touristSpawningEnabled") || tag.getBoolean("touristSpawningEnabled"),
                visitors,
                readHistory(tag.getList("visitHistory", Tag.TAG_COMPOUND)),
                readAmounts(tag.getCompound("wantedResources")),
                readAmounts(tag.getCompound("escrowedResources")));
        BlockPos position = new BlockPos(tag.getInt("posX"), tag.getInt("posY"), tag.getInt("posZ"));

        return Town.restore(tag.getUUID("id"), position, tag.getString("name"), state, town -> {
            PlatformCodec.readList(town.getPlatformManager(), tag);
            readEconomy(town.getEconomy(), tag.getCompound("economy"));
            if (tag.contains("production")) {
                readProduction(town.getProduction(), tag.getCompound("production"));
            }
            if (tag.contains("upgrades")) {
                readUpgrades(town.getUpgrades(), tag.getCompound("upgrades"));
            }
            if (tag.contains("contracts")) {
                readContracts(town.getContracts(), tag.getCompound("contracts"));
            }
            if (tag.contains("paymentBoard")) {
                town.getPaymentBoard().fromNBT(tag.getCompound("paymentBoard"));
            }
        });
    }

    // ===== Components =====

    public static void writeResources(TownResources resources, CompoundTag tag) {
        tag.put("resources", writeAmounts(resources.getAllResources()));
        tag.put("resourceFractions", writeDoubles(resources.getFractions()));
    }

    public static void readResources(TownResources resources, CompoundTag tag) {
        resources.restore(readAmounts(tag.getCompound("resources")),
                readDoubles(tag.getCompound("resourceFractions")));
    }

    public static void writeEconomy(TownEconomyComponent economy, CompoundTag tag) {
        tag.putInt("population", (int) economy.getPopulation());
        writeResources(economy.getResources(), tag);
    }

    public static void readEconomy(TownEconomyComponent economy, CompoundTag tag) {
        economy.restorePopulation(tag.getInt("population"));
        readResources(economy.getResources(), tag);
    }

    public static void writeProduction(TownProductionComponent production, CompoundTag tag) {
        tag.put("recipeProgress", writeFloats(production.getRecipeProgress()));
        tag.put("recipeCarry", writeDoubles(production.getRecipeCarry()));
        CompoundTag batches = new CompoundTag();
        production.getLastBatches().forEach(batches::putInt);
        tag.put("recipeBatches", batches);
        if (!Double.isNaN(production.getStoredShadowWage())) {
            tag.putDouble("shadowWage", production.getStoredShadowWage());
        }
    }

    public static void readProduction(TownProductionComponent production, CompoundTag tag) {
        production.restore(readFloats(tag.getCompound("recipeProgress")),
                readDoubles(tag.getCompound("recipeCarry")),
                readValues(tag.getCompound("recipeBatches"), CompoundTag::getInt));
        production.restoreShadowWage(tag.contains("shadowWage") ? tag.getDouble("shadowWage") : Double.NaN);
    }

    public static void writeUpgrades(TownUpgradeComponent upgrades, CompoundTag tag) {
        ListTag levels = new ListTag();
        upgrades.getUpgradeLevels().forEach((node, level) -> {
            CompoundTag nodeTag = new CompoundTag();
            nodeTag.putString("id", node);
            nodeTag.putInt("lvl", level);
            levels.add(nodeTag);
        });
        tag.put("upgradeLevels", levels);
        if (upgrades.getCurrentResearchNode() != null) {
            tag.putString("currentResearch", upgrades.getCurrentResearchNode());
            tag.putFloat("researchProgress", upgrades.getResearchProgress());
        } else {
            tag.putLong("idleTicks", upgrades.getIdleTicks());
        }
        tag.put("flatModifiers", writeFloats(upgrades.getFlatModifiers()));
    }

    public static void readUpgrades(TownUpgradeComponent upgrades, CompoundTag tag) {
        Map<String, Integer> levels = new LinkedHashMap<>();
        ListTag list = tag.getList("upgradeLevels", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag nodeTag = list.getCompound(i);
            levels.put(nodeTag.getString("id"), nodeTag.getInt("lvl"));
        }
        boolean researching = tag.contains("currentResearch");
        upgrades.restore(levels,
                researching ? tag.getString("currentResearch") : null,
                researching ? tag.getFloat("researchProgress") : 0,
                researching ? 0 : tag.getLong("idleTicks"),
                readFloats(tag.getCompound("flatModifiers")));
    }

    public static void writeContracts(TownContractComponent contracts, CompoundTag tag) {
        tag.putLong("lastContractCheckTime", contracts.getLastContractCheckTime());
        CompoundTag unsold = new CompoundTag();
        contracts.getUnsoldInRow().forEach(unsold::putInt);
        tag.put("unsoldInRow", unsold);
        CompoundTag paused = new CompoundTag();
        contracts.getRelistPausedUntil().forEach(paused::putLong);
        tag.put("relistPausedUntil", paused);
        CompoundTag sinceSale = new CompoundTag();
        contracts.getUnsoldSinceSale().forEach(sinceSale::putInt);
        tag.put("unsoldSinceSale", sinceSale);
    }

    public static void readContracts(TownContractComponent contracts, CompoundTag tag) {
        contracts.restoreLastContractCheckTime(tag.getLong("lastContractCheckTime"));
        java.util.Map<String, Integer> unsold = new java.util.TreeMap<>();
        CompoundTag unsoldTag = tag.getCompound("unsoldInRow");
        for (String key : unsoldTag.getAllKeys()) {
            unsold.put(key, unsoldTag.getInt(key));
        }
        java.util.Map<String, Long> paused = new java.util.TreeMap<>();
        CompoundTag pausedTag = tag.getCompound("relistPausedUntil");
        for (String key : pausedTag.getAllKeys()) {
            paused.put(key, pausedTag.getLong(key));
        }
        contracts.restoreRelist(unsold, paused, readValues(tag.getCompound("unsoldSinceSale"), CompoundTag::getInt));
    }

    // ===== Values =====

    private static ListTag writeHistory(List<VisitHistoryRecord> history) {
        ListTag list = new ListTag();
        for (VisitHistoryRecord record : history) {
            CompoundTag visit = new CompoundTag();
            visit.putLong("timestamp", record.getTimestamp());
            if (record.getOriginTownId() != null) {
                visit.putUUID("townId", record.getOriginTownId());
            }
            visit.putInt("count", record.getCount());
            BlockPos origin = record.getOriginPos();
            if (origin != null && !BlockPos.ZERO.equals(origin)) {
                CompoundTag pos = new CompoundTag();
                pos.putInt("x", origin.getX());
                pos.putInt("y", origin.getY());
                pos.putInt("z", origin.getZ());
                visit.put("pos", pos);
            }
            list.add(visit);
        }
        return list;
    }

    private static List<VisitHistoryRecord> readHistory(ListTag list) {
        List<VisitHistoryRecord> history = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag visit = list.getCompound(i);
            if (!visit.contains("townId")) {
                continue;
            }
            BlockPos origin = BlockPos.ZERO;
            if (visit.contains("pos")) {
                CompoundTag pos = visit.getCompound("pos");
                origin = new BlockPos(pos.getInt("x"), pos.getInt("y"), pos.getInt("z"));
            }
            history.add(new VisitHistoryRecord(visit.getLong("timestamp"), visit.getUUID("townId"),
                    visit.getInt("count"), origin));
        }
        return history;
    }

    private static CompoundTag writeAmounts(Map<String, Long> values) {
        CompoundTag tag = new CompoundTag();
        values.forEach(tag::putLong);
        return tag;
    }

    private static CompoundTag writeFloats(Map<String, Float> values) {
        CompoundTag tag = new CompoundTag();
        values.forEach(tag::putFloat);
        return tag;
    }

    private static CompoundTag writeDoubles(Map<String, Double> values) {
        CompoundTag tag = new CompoundTag();
        values.forEach(tag::putDouble);
        return tag;
    }

    private static Map<String, Long> readAmounts(CompoundTag tag) {
        return readValues(tag, CompoundTag::getLong);
    }

    private static Map<String, Float> readFloats(CompoundTag tag) {
        return readValues(tag, CompoundTag::getFloat);
    }

    private static Map<String, Double> readDoubles(CompoundTag tag) {
        return readValues(tag, CompoundTag::getDouble);
    }

    private static <V> Map<String, V> readValues(CompoundTag tag, BiFunction<CompoundTag, String, V> get) {
        Map<String, V> values = new HashMap<>();
        for (String key : tag.getAllKeys()) {
            values.put(key, get.apply(tag, key));
        }
        return values;
    }
}
