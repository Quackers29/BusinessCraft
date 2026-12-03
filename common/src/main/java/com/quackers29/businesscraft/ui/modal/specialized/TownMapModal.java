package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.network.packets.ui.ClientTownMapCache;
import com.quackers29.businesscraft.network.packets.ui.RequestTownMapDataPacket;
import com.quackers29.businesscraft.network.packets.ui.RequestTownPlatformDataPacket;
import com.quackers29.businesscraft.network.packets.ui.TownMapDataResponsePacket;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Map view of all towns: positions, distances, and the platforms and boundary of a selected town.
 * The screen wires together {@link TownMapState}, {@link TownMapRenderer} and
 * {@link TownMapInputHandler}, and talks to the server.
 */
public class TownMapModal extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownMapModal.class);

    private static final int CLOSE_WIDTH = 60;
    private static final int RECENTER_WIDTH = 80;
    private static final int BUTTON_GAP = 6;

    private final Screen parentScreen;
    private final Consumer<TownMapModal> onCloseCallback;
    private final TownMapState state;
    private final TownMapRenderer renderer;
    private final TownMapInputHandler input;

    /**
     * @param parentScreen    The parent screen to return to when closing
     * @param currentTownPos  The position of the current town (for recentering)
     * @param onCloseCallback Optional callback to execute when closing (can be null)
     */
    public TownMapModal(Screen parentScreen, BlockPos currentTownPos, Consumer<TownMapModal> onCloseCallback) {
        super(Component.literal("Town Map"));
        this.parentScreen = parentScreen;
        this.onCloseCallback = onCloseCallback;
        this.state = new TownMapState(currentTownPos);
        this.renderer = new TownMapRenderer(state);
        this.input = new TownMapInputHandler(state, this::requestTownPlatformData);
    }

    @Override
    protected void init() {
        super.init();
        state.layout(width, height, font.lineHeight,
                Math.max(font.width("-10000"), font.width("10000")), font.width("X"));
        requestTownData();
        state.recenter();
        createButtons();
        DebugConfig.debug(LOGGER, DebugConfig.UI_MANAGERS, "TownMapModal initialized with {} towns",
                state.towns().size());
    }

    private void createButtons() {
        int closeX = state.panelLeft + state.panelWidth - CLOSE_WIDTH - TownMapState.BUTTON_ROW_PAD;
        int recenterX = closeX - BUTTON_GAP - RECENTER_WIDTH;
        addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
                .pos(closeX, state.buttonRowTop)
                .size(CLOSE_WIDTH, TownMapState.BUTTON_ROW_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Recenter"), button -> state.recenter())
                .pos(recenterX, state.buttonRowTop)
                .size(RECENTER_WIDTH, TownMapState.BUTTON_ROW_HEIGHT)
                .build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTicks) {
        renderBackground(guiGraphics);
        guiGraphics.fill(0, 0, width, height, UiTheme.OVERLAY);
        renderer.render(guiGraphics, font, title, mouseX, mouseY);
        super.render(guiGraphics, mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return input.mouseClicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return input.mouseDragged(mouseX, mouseY, button)
                || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return input.mouseReleased(button) || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return input.mouseScrolled(mouseX, mouseY, delta) || super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        // Clear the cache so the next open starts from fresh data
        ClientTownMapCache.getInstance().clear();
        // The callback runs before switching screens
        if (onCloseCallback != null) {
            onCloseCallback.accept(this);
        }
        this.minecraft.setScreen(parentScreen);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Hands the map the towns already known to the client. */
    public void setTownData(Map<UUID, TownMapDataResponsePacket.TownMapInfo> townData) {
        state.setTowns(townData);
    }

    /** Called when new town data arrives from the server. */
    public void refreshFromCache() {
        ClientTownMapCache cache = ClientTownMapCache.getInstance();
        if (cache.hasData()) {
            state.setTowns(cache.getAllTowns());
        }
    }

    /** Called when platform data for a town arrives from the server. */
    public void refreshPlatformData(UUID townId, Map<UUID, TownPlatformDataResponsePacket.PlatformInfo> platforms) {
        state.applyPlatforms(townId, platforms);
    }

    /** Called with the live town info (including the boundary) that comes with platform data. */
    public void refreshTownData(UUID townId, TownPlatformDataResponsePacket.TownInfo townInfo) {
        state.applyTownInfo(townId, townInfo);
    }

    /** Asks for fresh town data. Towns already on screen stay until the answer arrives. */
    private void requestTownData() {
        try {
            PlatformAccess.getNetworkMessages().sendToServer(new RequestTownMapDataPacket());
        } catch (Exception e) {
            LOGGER.error("Failed to load town data for map", e);
        }
    }

    private void requestTownPlatformData(UUID townId) {
        try {
            PlatformAccess.getNetworkMessages().sendToServer(new RequestTownPlatformDataPacket(townId));
        } catch (Exception e) {
            LOGGER.error("Failed to request platform data for town {}", townId, e);
        }
    }
}
