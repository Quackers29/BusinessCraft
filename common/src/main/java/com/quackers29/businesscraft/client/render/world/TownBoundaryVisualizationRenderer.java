package com.quackers29.businesscraft.client.render.world;

import com.quackers29.businesscraft.config.VisualizationConfig;
import com.quackers29.businesscraft.api.RenderHelper;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.packets.ui.BoundarySyncRequestPacket;
import com.quackers29.businesscraft.debug.DebugConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.function.Consumer;

/** Renders circular town boundaries from server-synced radius; integrates with {@link VisualizationManager}. */
public class TownBoundaryVisualizationRenderer extends WorldVisualizationRenderer {
    private static final int SYNC_INTERVAL_MILLIS = 2000;

    private static final Logger LOGGER = LoggerFactory.getLogger(TownBoundaryVisualizationRenderer.class);

    private static final LineRenderer3D.Color BOUNDARY_COLOR = LineRenderer3D.Color.GREEN;

    // Global sync tracking (shared across all boundary visualizations)
    private static long lastGlobalSyncTime = 0;

    public TownBoundaryVisualizationRenderer() {
        super(new RenderConfig()
                .maxRenderDistance(() -> VisualizationConfig.get().boundaryRenderDistance)
                .renderStage(RenderHelper.RenderStage.AFTER_TRANSLUCENT_BLOCKS));
    }

    @Override
    protected String getVisualizationType() {
        return VisualizationManager.TYPE_TOWN_BOUNDARY;
    }

    @Override
    protected VisualizationData createVisualization(Level level, VisualizationManager.VisualizationEntry entry) {
        BlockPos pos = entry.getPosition();
        if (!(level.getBlockEntity(pos) instanceof TownInterfaceEntity town) || town.getTownId() == null) {
            return null;
        }
        ClientTownIndicatorCache.get().track(pos);
        return new VisualizationData(VisualizationManager.TYPE_TOWN_BOUNDARY, pos, null);
    }

    @Override
    protected void renderVisualization(Object renderEvent, VisualizationData visualization) {
        // Only render once the server has sent a boundary > 0
        int radius = ClientTownIndicatorCache.get().getBoundaryRadius(visualization.getPosition());
        if (radius <= 0) {
            return;
        }

        RenderHelper renderHelper = PlatformAccess.getRender();
        if (renderHelper == null)
            return;

        Object poseStackObj = renderHelper.getPoseStack(renderEvent);
        if (!(poseStackObj instanceof com.mojang.blaze3d.vertex.PoseStack poseStack)) {
            return;
        }

        LineRenderer3D.Color boundaryColor = BOUNDARY_COLOR;

        // Create boundary configuration for circles - simple solid line
        BoundaryRenderer3D.BoundaryConfig config = new BoundaryRenderer3D.BoundaryConfig()
                .shape(BoundaryRenderer3D.BoundaryShape.CIRCLE)
                .lineConfig(new LineRenderer3D.LineConfig()
                        .style(LineRenderer3D.LineStyle.SOLID)
                        .thickness(0.05f)
                        .yOffset(0.1f));

        // Render circular boundary around the town center
        BoundaryRenderer3D.renderCircularBoundaryFromCenter(
                poseStack,
                visualization.getPosition(),
                radius,
                boundaryColor,
                config);
    }

    @Override
    protected void onPreRender(Object renderEvent, Level level) {
        VisualizationManager manager = VisualizationManager.getInstance();

        // Clean up expired boundary visualizations, then forget their indicator state
        manager.cleanupExpired(VisualizationManager.TYPE_TOWN_BOUNDARY);
        ClientTownIndicatorCache.get().retainOnly(manager
                .getActiveVisualizations(VisualizationManager.TYPE_TOWN_BOUNDARY)
                .stream().map(VisualizationManager.VisualizationEntry::getPosition).toList());

        // Periodically request boundary sync for all active visualizations
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastGlobalSyncTime >= SYNC_INTERVAL_MILLIS) {
            requestBoundaryUpdatesForActiveVisualizations(level);
            lastGlobalSyncTime = currentTime;
        }
    }

    private void requestBoundaryUpdatesForActiveVisualizations(Level level) {
        VisualizationManager manager = VisualizationManager.getInstance();

        // Get all active boundary visualizations and request updates
        List<VisualizationManager.VisualizationEntry> activeEntries = manager
                .getActiveVisualizations(VisualizationManager.TYPE_TOWN_BOUNDARY);

        requestBoundaries(activeEntries.stream().map(VisualizationManager.VisualizationEntry::getPosition).toList(),
                pos -> {
                    PlatformAccess.getNetworkMessages().sendToServer(new BoundarySyncRequestPacket(pos));
                    DebugConfig.debug(LOGGER, DebugConfig.UI_MANAGERS,
                            "Requested boundary sync for active town at {}", pos);
                });

        if (!activeEntries.isEmpty()) {
            DebugConfig.debug(LOGGER, DebugConfig.UI_MANAGERS,
                    "Sent {} boundary sync requests to server", activeEntries.size());
        }
    }

    /** Tracks each town before asking for it: a reply for an untracked town is dropped. */
    static void requestBoundaries(List<BlockPos> positions, Consumer<BlockPos> send) {
        for (BlockPos pos : positions) {
            ClientTownIndicatorCache.get().track(pos);
            send.accept(pos);
        }
    }

    @Override
    public void cleanup() {
        VisualizationManager.getInstance().clearType(VisualizationManager.TYPE_TOWN_BOUNDARY);
        ClientTownIndicatorCache.get().clear();
    }

    public static void showTownBoundaryVisualization(BlockPos townBlockPos, long gameTime) {
        VisualizationManager.getInstance().showVisualization(
                VisualizationManager.TYPE_TOWN_BOUNDARY,
                townBlockPos,
                null);
    }

    public static void hideTownBoundaryVisualization(BlockPos townBlockPos) {
        VisualizationManager.getInstance().hideVisualizationAt(
                VisualizationManager.TYPE_TOWN_BOUNDARY,
                townBlockPos);
    }

    public static boolean isTownBoundaryVisualizationActive(BlockPos townBlockPos) {
        return VisualizationManager.getInstance().shouldShowVisualization(
                VisualizationManager.TYPE_TOWN_BOUNDARY,
                townBlockPos);
    }
}
