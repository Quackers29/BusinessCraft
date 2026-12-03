package com.quackers29.businesscraft.client.render.world;

import com.quackers29.businesscraft.config.VisualizationConfig;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.client.ClientStateReset;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class VisualizationManager {
    /** Most outlines of one kind shown at once; the oldest are dropped beyond this. */
    public static final int MAX_ACTIVE = 50;

    private static final VisualizationManager INSTANCE = new VisualizationManager();

    static {
        ClientStateReset.registerLevel("visualizations", () -> INSTANCE.clearAll());
    }
    
    public static class VisualizationEntry {
        private final String type;
        private final BlockPos position;
        private final Object data;
        private final long startTime;
        private final long duration;
        private final Map<String, Object> properties;
        
        public VisualizationEntry(String type, BlockPos position, Object data, long startTime, long duration) {
            this.type = type;
            this.position = position;
            this.data = data;
            this.startTime = startTime;
            this.duration = duration;
            this.properties = new HashMap<>();
        }
        
        public String getType() { return type; }
        public BlockPos getPosition() { return position; }
        public Object getData() { return data; }
        public long getStartTime() { return startTime; }
        public long getDuration() { return duration; }
        public Map<String, Object> getProperties() { return properties; }
        
        public boolean isExpired(long currentTime) {
            return duration > 0 && (currentTime - startTime) > duration;
        }
        
        public long getRemainingTime(long currentTime) {
            if (duration <= 0) return Long.MAX_VALUE;
            return Math.max(0, duration - (currentTime - startTime));
        }
        
        public float getProgress(long currentTime) {
            if (duration <= 0) return 0.0f;
            return Math.min(1.0f, (float)(currentTime - startTime) / duration);
        }
        
        @SuppressWarnings("unchecked")
        public <T> T getData(Class<T> clazz) {
            return clazz.isInstance(data) ? (T) data : null;
        }
        
        public VisualizationEntry setProperty(String key, Object value) {
            properties.put(key, value);
            return this;
        }
        
        @SuppressWarnings("unchecked")
        public <T> T getProperty(String key, Class<T> clazz) {
            Object value = properties.get(key);
            return clazz.isInstance(value) ? (T) value : null;
        }
    }
    
    public static class VisualizationTypeConfig {
        private final String typeName;

        public VisualizationTypeConfig(String typeName) {
            this.typeName = typeName;
        }

        public String getTypeName() { return typeName; }
        public long getDefaultDuration() { return VisualizationConfig.get().durationTicks; }
        public int getMaxActiveVisualizations() { return MAX_ACTIVE; }
    }
    
    // Thread-safe storage for visualization entries and configurations
    private final Map<String, VisualizationTypeConfig> typeConfigs = new ConcurrentHashMap<>();
    private final Map<String, List<VisualizationEntry>> activeVisualizations = new ConcurrentHashMap<>();
    private final Map<String, WorldVisualizationRenderer> registeredRenderers = new ConcurrentHashMap<>();
    
    public static final String TYPE_PLATFORM = "platform";
    public static final String TYPE_TOWN_BOUNDARY = "town_boundary";
    
    private VisualizationManager() {
        registerVisualizationType(new VisualizationTypeConfig(TYPE_PLATFORM));
        registerVisualizationType(new VisualizationTypeConfig(TYPE_TOWN_BOUNDARY));
    }
    
    public static VisualizationManager getInstance() {
        return INSTANCE;
    }
    
    public void registerVisualizationType(VisualizationTypeConfig config) {
        typeConfigs.put(config.getTypeName(), config);
        activeVisualizations.put(config.getTypeName(), Collections.synchronizedList(new ArrayList<>()));
    }
    
    public void registerRenderer(String type, WorldVisualizationRenderer renderer) {
        registeredRenderers.put(type, renderer);
    }
    
    public void showVisualization(String type, BlockPos position, Object data) {
        VisualizationTypeConfig config = typeConfigs.get(type);
        if (config == null) {
            throw new IllegalArgumentException("Unknown visualization type: " + type);
        }
        
        showVisualization(type, position, data, config.getDefaultDuration());
    }
    
    public void showVisualization(String type, BlockPos position, Object data, long duration) {
        VisualizationTypeConfig config = typeConfigs.get(type);
        if (config == null) {
            throw new IllegalArgumentException("Unknown visualization type: " + type);
        }
        
        List<VisualizationEntry> typeVisualizations = activeVisualizations.get(type);
        if (typeVisualizations == null) {
            return;
        }
        
        long currentTime = getCurrentTime();
        
        synchronized (typeVisualizations) {
            // One visualization per position: a new one replaces the old
            typeVisualizations.removeIf(entry -> entry.getPosition().equals(position));

            // Drop the oldest entries beyond the configured limit
            typeVisualizations.sort(Comparator.comparingLong(VisualizationEntry::getStartTime));
            while (!typeVisualizations.isEmpty() && typeVisualizations.size() >= config.getMaxActiveVisualizations()) {
                typeVisualizations.remove(0);
            }

            typeVisualizations.add(new VisualizationEntry(type, position, data, currentTime, duration));
        }
    }
    
    public void hideVisualization(String type) {
        List<VisualizationEntry> typeVisualizations = activeVisualizations.get(type);
        if (typeVisualizations != null) {
            typeVisualizations.clear();
        }
    }
    
    public void hideVisualizationAt(String type, BlockPos position) {
        List<VisualizationEntry> typeVisualizations = activeVisualizations.get(type);
        if (typeVisualizations != null) {
            typeVisualizations.removeIf(entry -> entry.getPosition().equals(position));
        }
    }
    
    public boolean shouldShowVisualization(String type, BlockPos position) {
        List<VisualizationEntry> typeVisualizations = activeVisualizations.get(type);
        if (typeVisualizations == null) {
            return false;
        }
        
        long currentTime = getCurrentTime();
        
        synchronized (typeVisualizations) {
            return typeVisualizations.stream()
                .anyMatch(entry -> entry.getPosition().equals(position) && !entry.isExpired(currentTime));
        }
    }
    
    public List<VisualizationEntry> getActiveVisualizations(String type) {
        List<VisualizationEntry> typeVisualizations = activeVisualizations.get(type);
        if (typeVisualizations == null) {
            return Collections.emptyList();
        }
        
        synchronized (typeVisualizations) {
            return new ArrayList<>(typeVisualizations);
        }
    }
    
    public List<VisualizationEntry> getVisualizationsAt(String type, BlockPos position) {
        return getActiveVisualizations(type).stream()
            .filter(entry -> entry.getPosition().equals(position))
            .filter(entry -> !entry.isExpired(getCurrentTime()))
            .toList();
    }
    
    public void cleanupExpired() {
        long currentTime = getCurrentTime();
        
        for (List<VisualizationEntry> typeVisualizations : activeVisualizations.values()) {
            typeVisualizations.removeIf(entry -> entry.isExpired(currentTime));
        }
    }
    
    public void cleanupExpired(String type) {
        List<VisualizationEntry> typeVisualizations = activeVisualizations.get(type);
        if (typeVisualizations != null) {
            long currentTime = getCurrentTime();
            typeVisualizations.removeIf(entry -> entry.isExpired(currentTime));
        }
    }
    
    public int getTotalActiveCount() {
        return activeVisualizations.values().stream()
            .mapToInt(List::size)
            .sum();
    }
    
    public int getActiveCount(String type) {
        List<VisualizationEntry> typeVisualizations = activeVisualizations.get(type);
        return typeVisualizations != null ? typeVisualizations.size() : 0;
    }
    
    public void clearAll() {
        for (List<VisualizationEntry> typeVisualizations : activeVisualizations.values()) {
            typeVisualizations.clear();
        }
    }
    
    public void clearType(String type) {
        List<VisualizationEntry> typeVisualizations = activeVisualizations.get(type);
        if (typeVisualizations != null) {
            typeVisualizations.clear();
        }
    }
    
    public void onLevelUnload() {
        for (Map.Entry<String, VisualizationTypeConfig> entry : typeConfigs.entrySet()) {
            clearType(entry.getKey());
        }
        
        for (WorldVisualizationRenderer renderer : registeredRenderers.values()) {
            renderer.cleanup();
        }
    }
    
    public WorldVisualizationRenderer getRenderer(String type) {
        return registeredRenderers.get(type);
    }
    
    public Set<String> getRegisteredTypes() {
        return Collections.unmodifiableSet(typeConfigs.keySet());
    }
    
    public VisualizationTypeConfig getTypeConfig(String type) {
        return typeConfigs.get(type);
    }
    
    protected long getCurrentTime() {
        com.quackers29.businesscraft.api.ClientHelper clientHelper = PlatformAccess.getClient();
        if (clientHelper != null) {
            Object levelObj = clientHelper.getClientLevel();
            if (levelObj instanceof Level level) {
                return level.getGameTime();
            }
        }
        return System.currentTimeMillis() / 50;
    }

}
