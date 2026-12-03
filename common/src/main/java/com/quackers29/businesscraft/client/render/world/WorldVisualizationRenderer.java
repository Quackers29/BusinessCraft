package com.quackers29.businesscraft.client.render.world;

import com.quackers29.businesscraft.config.VisualizationConfig;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.RenderHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.function.IntSupplier;

public abstract class WorldVisualizationRenderer {

    public static class RenderConfig {
        private IntSupplier maxRenderDistance = () -> VisualizationConfig.get().platformRenderDistance;
        private String renderStage = RenderHelper.RenderStage.AFTER_TRANSLUCENT_BLOCKS;
        
        /** Read on every frame, so a config reload applies without a restart. */
        public RenderConfig maxRenderDistance(IntSupplier distance) {
            this.maxRenderDistance = distance;
            return this;
        }
        
        public RenderConfig renderStage(String stage) {
            this.renderStage = stage;
            return this;
        }
        
        public int getMaxRenderDistance() { return maxRenderDistance.getAsInt(); }
        public String getRenderStage() { return renderStage; }
    }
    
    public static class VisualizationData {
        private final String type;
        private final BlockPos position;
        private final Object data;
        private final long creationTime;
        
        public VisualizationData(String type, BlockPos position, Object data) {
            this.type = type;
            this.position = position;
            this.data = data;
            this.creationTime = System.currentTimeMillis();
        }
        
        public String getType() { return type; }
        public BlockPos getPosition() { return position; }
        public Object getData() { return data; }
        public long getCreationTime() { return creationTime; }
        
        @SuppressWarnings("unchecked")
        public <T> T getData(Class<T> clazz) {
            return clazz.isInstance(data) ? (T) data : null;
        }
    }
    
    protected final RenderConfig config;
    
    public WorldVisualizationRenderer() {
        this(new RenderConfig());
    }
    
    public WorldVisualizationRenderer(RenderConfig config) {
        this.config = config;
    }
    
    /**
     * Per-frame entry point. Does nothing unless a visualization of this type is active, and then
     * only visits the positions the server sent, never the loaded chunks around the player.
     */
    public final void render(String renderStage, float partialTick, Object renderEvent) {
        VisualizationManager manager = VisualizationManager.getInstance();
        if (manager.getActiveCount(getVisualizationType()) == 0) {
            return;
        }

        RenderHelper renderHelper = PlatformAccess.getRender();
        if (renderHelper == null) {
            return;
        }
        
        // Check if we should render at this stage
        if (!renderHelper.isRenderStage(renderEvent, config.getRenderStage())) {
            return;
        }
        
        com.quackers29.businesscraft.api.ClientHelper clientHelper = PlatformAccess.getClient();
        if (clientHelper == null) return;
        
        Object levelObj = clientHelper.getClientLevel();
        if (!(levelObj instanceof Level level) || !level.isClientSide) {
            return;
        }
        
        Object playerObj = clientHelper.getClientPlayer();
        if (playerObj == null) {
            return;
        }
        
        net.minecraft.world.entity.player.Player player = (net.minecraft.world.entity.player.Player) playerObj;
        
        onPreRender(renderEvent, level);
        
        VisualizationTargets.forEachVisible(
                manager.getActiveVisualizations(getVisualizationType()),
                VisualizationManager.VisualizationEntry::getPosition,
                player.blockPosition(),
                config.getMaxRenderDistance(),
                pos -> level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4),
                entry -> {
                    VisualizationData visualization = createVisualization(level, entry);
                    if (visualization != null) {
                        renderVisualization(renderEvent, visualization);
                    }
                });
    }

    protected void onPreRender(Object renderEvent, Level level) {
    }

    /** The {@link VisualizationManager} type this renderer draws. */
    protected abstract String getVisualizationType();

    /** Builds what to draw for one active entry, or null if there is nothing to draw there. */
    protected abstract VisualizationData createVisualization(Level level, VisualizationManager.VisualizationEntry entry);

    protected abstract void renderVisualization(Object renderEvent, VisualizationData visualization);

    public void cleanup() {
    }

    public RenderConfig getConfig() {
        return config;
    }
    
}
