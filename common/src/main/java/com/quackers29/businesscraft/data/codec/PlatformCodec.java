package com.quackers29.businesscraft.data.codec;

import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.core.BlockCoord;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.platform.PlatformLearnedRoutes;
import com.quackers29.businesscraft.town.data.PlatformManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** NBT form of platforms, a town's platform list and learned routes. */
public final class PlatformCodec {
    private PlatformCodec() {
    }

    public static CompoundTag write(Platform platform) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", platform.getId());
        tag.putString("Name", platform.getName());
        tag.putBoolean("Enabled", platform.isEnabled());
        writePos(tag, "Start", platform.getStartPos());
        writePos(tag, "End", platform.getEndPos());

        CompoundTag destinations = new CompoundTag();
        int count = 0;
        for (UUID destination : platform.getEnabledDestinations()) {
            destinations.putUUID("Dest" + count++, destination);
        }
        destinations.putInt("Count", count);
        tag.put("Destinations", destinations);

        tag.putInt("SearchRadius", platform.getSearchRadius());
        tag.putInt("Spread", platform.getSpread());
        tag.putString("DestinationMode", platform.getDestinationMode().toConfigValue());
        tag.put("LearnedRoutes", writeRoutes(platform.getLearnedRoutes()));
        writePos(tag, "Interface", platform.getInterfacePos());
        return tag;
    }

    public static Platform read(CompoundTag tag) {
        Platform platform = new Platform(tag.getUUID("Id"));
        platform.setName(tag.getString("Name"));
        platform.setEnabled(tag.getBoolean("Enabled"));
        platform.setStartPos(readPos(tag, "Start"));
        platform.setEndPos(readPos(tag, "End"));
        platform.setInterfacePos(readPos(tag, "Interface"));

        CompoundTag destinations = tag.getCompound("Destinations");
        for (int i = 0; i < destinations.getInt("Count"); i++) {
            if (destinations.contains("Dest" + i)) {
                platform.enableDestination(destinations.getUUID("Dest" + i));
            }
        }

        platform.restoreSpawnArea(
                tag.contains("SearchRadius") ? tag.getInt("SearchRadius") : platform.getSearchRadius(),
                tag.contains("Spread") ? tag.getInt("Spread") : platform.getSpread());
        platform.setDestinationMode(tag.contains("DestinationMode")
                ? DestinationMode.fromConfig(tag.getString("DestinationMode"), TouristConfig.get().defaultDestinationMode)
                : TouristConfig.get().defaultDestinationMode);
        if (tag.contains("LearnedRoutes")) {
            readRoutes(platform.getLearnedRoutes(), tag.getCompound("LearnedRoutes"));
        }
        return platform;
    }

    /** Writes the town's platform list. It is written even when empty so a client copy is cleared. */
    public static void writeList(PlatformManager manager, CompoundTag tag) {
        ListTag list = new ListTag();
        for (Platform platform : manager.getPlatforms()) {
            list.add(write(platform));
        }
        tag.put("platforms", list);
    }

    /** Replaces the manager's list with the platforms in {@code tag}. */
    public static void readList(PlatformManager manager, CompoundTag tag) {
        ListTag list = tag.getList("platforms", Tag.TAG_COMPOUND);
        List<Platform> platforms = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            platforms.add(read(list.getCompound(i)));
        }
        manager.restorePlatforms(platforms);
    }

    public static CompoundTag writeRoutes(PlatformLearnedRoutes routes) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("LastDecayTick", routes.getLastDecayTick());
        ListTag list = new ListTag();
        routes.snapshotEntries().forEach((town, entry) -> {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putUUID("Town", town);
            entryTag.putDouble("Score", entry.score);
            entryTag.putLong("LastTick", entry.lastUpdateTick);
            entryTag.putDouble("AvgTripTicks", entry.avgTripDurationTicks);
            list.add(entryTag);
        });
        tag.put("Routes", list);
        return tag;
    }

    /** Replaces the learned routes with the tag's; an empty or missing tag clears them. */
    public static void readRoutes(PlatformLearnedRoutes routes, CompoundTag tag) {
        Map<UUID, PlatformLearnedRoutes.Entry> entries = new LinkedHashMap<>();
        if (tag == null || tag.isEmpty()) {
            routes.restore(-1L, entries);
            return;
        }
        long lastDecayTick = tag.contains("LastDecayTick") ? tag.getLong("LastDecayTick") : -1L;
        ListTag list = tag.getList("Routes", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entryTag = list.getCompound(i);
            entries.put(entryTag.getUUID("Town"), new PlatformLearnedRoutes.Entry(
                    entryTag.getDouble("Score"),
                    entryTag.getLong("LastTick"),
                    entryTag.getDouble("AvgTripTicks")));
        }
        routes.restore(lastDecayTick, entries);
    }

    private static void writePos(CompoundTag tag, String prefix, BlockCoord pos) {
        if (pos != null) {
            tag.putInt(prefix + "X", pos.x());
            tag.putInt(prefix + "Y", pos.y());
            tag.putInt(prefix + "Z", pos.z());
        }
    }

    private static BlockCoord readPos(CompoundTag tag, String prefix) {
        return tag.contains(prefix + "X")
                ? new BlockCoord(tag.getInt(prefix + "X"), tag.getInt(prefix + "Y"), tag.getInt(prefix + "Z"))
                : null;
    }
}
