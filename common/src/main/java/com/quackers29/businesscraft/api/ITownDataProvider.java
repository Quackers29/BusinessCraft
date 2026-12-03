package com.quackers29.businesscraft.api;

import com.quackers29.businesscraft.core.ResourceId;
import net.minecraft.core.BlockPos;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ITownDataProvider {
    UUID getTownId();

    String getTownName();

    void addResource(String resourceId, long count);

    long getResourceCount(String resourceId);

    Map<String, Long> getAllResources();

    long getCommunalStorageCount(ResourceId item);

    Map<ResourceId, Long> getAllCommunalStorageItems();

    long getPopulation();

    long getTouristCount();

    long getMaxTourists();

    boolean canAddMoreTourists();

    long getWorkUnits();

    long getWorkUnitCap();

    boolean isTouristSpawningEnabled();

    void setTouristSpawningEnabled(boolean enabled);

    boolean canSpawnTourists();

    void markDirty();

    BlockPos getPosition();

    void addVisitor(UUID fromTownId);

    int getTotalVisitors();

    void recordVisit(UUID originTownId, int count, BlockPos originPos);

    List<VisitHistoryRecord> getVisitHistory();

    class VisitHistoryRecord {
        private final long timestamp;
        private final UUID originTownId;
        private final int count;
        private final BlockPos originPos;

        public VisitHistoryRecord(long timestamp, UUID originTownId, int count, BlockPos originPos) {
            this.timestamp = timestamp;
            this.originTownId = originTownId;
            this.count = count;
            this.originPos = originPos;
        }

        public long getTimestamp() {
            return timestamp;
        }

        public UUID getOriginTownId() {
            return originTownId;
        }

        public int getCount() {
            return count;
        }

        public BlockPos getOriginPos() {
            return originPos;
        }
    }
}
