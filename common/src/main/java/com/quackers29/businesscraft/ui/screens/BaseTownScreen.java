package com.quackers29.businesscraft.ui.screens;

import com.quackers29.businesscraft.api.DevShowcaseHooks;
import com.quackers29.businesscraft.api.ITownDataProvider;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.data.cache.TownDataCache;
import com.quackers29.businesscraft.data.cache.TownDataCacheManager;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.menu.TownInterfaceMenu;
import com.quackers29.businesscraft.ui.components.basic.BCComponent;
import com.quackers29.businesscraft.ui.components.basic.BCPanel;
import com.quackers29.businesscraft.ui.components.basic.UIComponent;
import com.quackers29.businesscraft.ui.components.containers.BCTabPanel;
import com.quackers29.businesscraft.ui.layout.TownScreenLayout;
import com.quackers29.businesscraft.ui.modal.core.BCPopupScreen;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.util.ScreenLifecycleGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Base class for town-related screens providing common functionality.
 * It owns the panel chrome, layout, tab memory, popup, rendering order, input
 * routing and lifecycle; subclasses supply the tabs and the bottom button row.
 */
public abstract class BaseTownScreen<T extends TownInterfaceMenu> extends AbstractContainerScreen<T> {

    /**
     * Helper to get Minecraft instance safely across platforms.
     * Fixes NoSuchMethodError in Fabric where getMinecraft() might be protected or
     * mapped differently.
     */
    public Minecraft getMinecraft() {
        return this.minecraft;
    }

    // Common screen components
    protected BCTabPanel tabPanel;

    // Popup management
    protected BCPopupScreen activePopup = null;

    // Cache management
    protected int updateCounter = 0;
    protected static final int REFRESH_INTERVAL = 600; // Ticks between forced cache refreshes (30 seconds - reduced
                                                       // from 5s after fixing sync issues)
    protected TownDataCacheManager cacheManager;

    // Resource cleanup management
    private final ScreenLifecycleGuard lifecycle = new ScreenLifecycleGuard();

    private TownScreenLayout.Chrome layoutChrome = new TownScreenLayout.Chrome(
            TownScreenLayout.DEFAULT_TITLE_MARGIN,
            TownScreenLayout.DEFAULT_BOTTOM_GAP,
            TownScreenLayout.DEFAULT_BOTTOM_ROW_HEIGHT);

    // Logger for all town screens
    protected static final Logger LOGGER = LoggerFactory.getLogger(BaseTownScreen.class);

    /**
     * Creates a new base town screen.
     * 
     * @param menu      The menu instance
     * @param inventory Player inventory
     * @param title     Screen title
     */
    public BaseTownScreen(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title);

        // Set standard dimensions for town screens
        this.imageWidth = TownScreenLayout.PANEL_WIDTH;
        this.imageHeight = TownScreenLayout.PANEL_HEIGHT;

        // Move the inventory label off-screen to hide it
        this.inventoryLabelY = 300; // Position it below the visible area

        initializeCacheManager();
        createControllers();

        DebugConfig.debug(LOGGER, DebugConfig.UI_BASE_SCREEN, "BaseTownScreen initialized: {}",
                this.getClass().getSimpleName());
    }

    /**
     * Initializes the cache manager with town data.
     */
    protected void initializeCacheManager() {
        TownDataCache dataCache = null;
        if (menu instanceof TownInterfaceMenu) {
            ITownDataProvider dataProvider = ((TownInterfaceMenu) menu).getTownDataProvider();
            if (dataProvider != null) {
                dataCache = new TownDataCache(dataProvider);
            }
        }
        this.cacheManager = new TownDataCacheManager(dataCache, menu);
    }

    /**
     * Builds the subclass controllers. Runs from the constructor, and again when the
     * screen is shown after {@link #removed()} released them.
     */
    protected abstract void createControllers();

    /** Builds the tabs for the current layout. */
    protected abstract BCTabPanel createTabPanel();

    /** Draws the button row under the panel. Only called once the tabs exist. */
    protected abstract void renderBottomBar(GuiGraphics graphics, int mouseX, int mouseY);

    protected abstract boolean clickBottomBar(double mouseX, double mouseY, int button);

    @Override
    protected void init() {
        // Returning from a child screen reuses this instance after removed() released its controllers.
        lifecycle.init(this::createControllers);
        super.init();
        applyTownLayout();

        this.tabPanel = createTabPanel();

        // Restore the last active tab after initialization
        restoreActiveTab();

        onTownLayoutApplied();
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        super.resize(minecraft, width, height);
        applyTownLayout();
        repositionTabPanel();
        onTownLayoutApplied();
    }

    /**
     * Centres panel + title + bottom buttons in the scaled viewport.
     */
    protected void applyTownLayout() {
        this.layoutChrome = TownScreenLayout.fitChrome(this.height, this.imageHeight);
        this.leftPos = TownScreenLayout.panelLeftX(this.width, this.imageWidth);
        this.topPos = TownScreenLayout.panelTopY(this.height, this.imageHeight, layoutChrome);
        if (DevShowcaseHooks.get().isShowcaseActive()) {
            LOGGER.info(
                    "Showcase town layout: scaled={}x{} topPos={} chrome={} bottomRowBottom={} marginTop={} marginBottom={}",
                    this.width,
                    this.height,
                    this.topPos,
                    layoutChrome,
                    TownScreenLayout.bottomRowBottomY(this.height, this.imageHeight, layoutChrome),
                    TownScreenLayout.topMargin(this.height, this.imageHeight, layoutChrome),
                    TownScreenLayout.bottomMargin(this.height, this.imageHeight, layoutChrome));
        }
    }

    protected void repositionTabPanel() {
        if (tabPanel == null) {
            return;
        }
        int pad = getScreenPadding();
        tabPanel.position(getLeftPos() + pad, getTopPos() + pad);
    }

    public int getTitleMarginAbove() {
        return layoutChrome.titleMargin();
    }

    public int getBottomButtonGap() {
        return layoutChrome.bottomGap();
    }

    public int getBottomButtonRowHeight() {
        return layoutChrome.bottomRowHeight();
    }

    /**
     * Subclasses refresh managers that depend on {@link #leftPos} / {@link #topPos}.
     */
    protected void onTownLayoutApplied() {
    }

    /**
     * Saves the currently active tab for restoration after screen switches.
     */
    public void saveActiveTab() {
        if (tabPanel != null && tabPanel.getActiveTabId() != null) {
            TownTabMemory.remember(tabPanel.getActiveTabId());
            DebugConfig.debug(LOGGER, DebugConfig.UI_BASE_SCREEN, "Saved active tab: {}", TownTabMemory.get());
        }
    }

    /**
     * Restores the previously saved active tab.
     */
    private void restoreActiveTab() {
        if (tabPanel != null) {
            tabPanel.setActiveTab(TownTabMemory.get());
            DebugConfig.debug(LOGGER, DebugConfig.UI_BASE_SCREEN, "Restored active tab: {}", TownTabMemory.get());
        }
    }

    public void playButtonClickSound() {
        com.quackers29.businesscraft.api.ClientHelper clientHelper = PlatformAccess.getClient();
        if (clientHelper != null) {
            Object soundManagerObj = clientHelper.getSoundManager();
            if (soundManagerObj instanceof net.minecraft.client.sounds.SoundManager soundManager) {
                soundManager.play(
                        net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
            }
        }
    }

    /** Shows a popup over this screen, or clears it with null. */
    public void setActivePopup(BCPopupScreen popup) {
        this.activePopup = popup;
    }

    public BCPopupScreen getActivePopup() {
        return activePopup;
    }

    public BCTabPanel getTabPanel() {
        return tabPanel;
    }

    public TownDataCacheManager getCacheManager() {
        return cacheManager;
    }

    public int getLeftPos() {
        return this.leftPos;
    }

    public int getTopPos() {
        return this.topPos;
    }

    public int getImageWidth() {
        return this.imageWidth;
    }

    public int getImageHeight() {
        return this.imageHeight;
    }

    public int getScreenPadding() {
        return 10; // Standard screen padding
    }

    public void addRenderableWidget(Button widget) {
        super.addRenderableWidget(widget);
    }

    // ===== Rendering =====

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        refreshCachePeriodically();
        renderPanel(graphics);

        if (tabPanel != null) {
            tabPanel.render(graphics, tabPanel.getX(), tabPanel.getY(), mouseX, mouseY);
            renderBottomBar(graphics, mouseX, mouseY);
        }

        graphics.drawString(this.font, this.title, leftPos + imageWidth / 2 - this.font.width(this.title) / 2,
                topPos - getTitleMarginAbove(), UiTheme.GOLD, false);

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 100); // Move tooltips to front layer
        renderTooltip(graphics, mouseX, mouseY);
        graphics.pose().popPose();

        // Popups last so they sit above everything; they handle their own depth.
        if (activePopup != null && activePopup.isVisible()) {
            activePopup.render(graphics, 0, 0, mouseX, mouseY);
        }
    }

    private void refreshCachePeriodically() {
        if (++updateCounter >= REFRESH_INTERVAL) {
            updateCounter = 0;
            cacheManager.invalidateCache();
        }
    }

    /** Dimmed world, then the panel fill and its frame. */
    private void renderPanel(GuiGraphics graphics) {
        renderBackground(graphics);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, UiTheme.PANEL);
        graphics.hLine(leftPos, leftPos + imageWidth - 1, topPos, UiTheme.BORDER);
        graphics.hLine(leftPos, leftPos + imageWidth - 1, topPos + imageHeight - 1, UiTheme.BORDER);
        graphics.vLine(leftPos, topPos, topPos + imageHeight - 1, UiTheme.BORDER);
        graphics.vLine(leftPos + imageWidth - 1, topPos, topPos + imageHeight - 1, UiTheme.BORDER);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY) {
        // Background rendering is handled in render() method
    }

    // ===== Input: popup first, then tabs, then the bottom row, then vanilla =====

    private BCPopupScreen visiblePopup() {
        return activePopup != null && activePopup.isVisible() ? activePopup : null;
    }

    /** The visible components inside the selected tab. */
    private List<BCComponent> activeTabChildren() {
        List<BCComponent> children = new ArrayList<>();
        BCPanel panel = tabPanel == null ? null : tabPanel.getTabPanel(tabPanel.getActiveTabId());
        if (panel != null) {
            for (UIComponent child : panel.getChildren()) {
                if (child instanceof BCComponent component && component.isVisible()) {
                    children.add(component);
                }
            }
        }
        return children;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        BCPopupScreen popup = visiblePopup();
        if (popup != null && popup.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (tabPanel != null && tabPanel.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (clickBottomBar(mouseX, mouseY, button)) {
            playButtonClickSound();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        BCPopupScreen popup = visiblePopup();
        if (popup != null && popup.mouseDragged(mouseX, mouseY, button, dragX, dragY)) {
            return true;
        }
        if (tabPanel != null) {
            // The resources list needs drags forwarded to its scrollbar
            if ("resources".equals(tabPanel.getActiveTabId())) {
                for (BCComponent child : activeTabChildren()) {
                    if (child.mouseDragged(mouseX, mouseY, button, dragX, dragY)) {
                        return true;
                    }
                }
            }
            if (tabPanel.mouseDragged(mouseX, mouseY, button, dragX, dragY)) {
                return true;
            }
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (tabPanel != null && tabPanel.mouseReleased(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        BCPopupScreen popup = visiblePopup();
        if (popup != null && popup.mouseScrolled(mouseX, mouseY, delta)) {
            return true;
        }
        for (BCComponent child : activeTabChildren()) {
            if (child.mouseScrolled(mouseX, mouseY, delta)) {
                return true;
            }
        }
        if (tabPanel != null && tabPanel.mouseScrolled(mouseX, mouseY, delta)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        BCPopupScreen popup = visiblePopup();
        if (popup != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                return popup.keyPressed(keyCode, scanCode, modifiers);
            }
            // A text input popup swallows every other key, so "e" cannot close the screen under it
            if (popup.keyPressed(keyCode, scanCode, modifiers) || popup.isInputPopup()) {
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        BCPopupScreen popup = visiblePopup();
        if (popup != null && popup.charTyped(c, modifiers)) {
            return true;
        }
        return super.charTyped(c, modifiers);
    }

    // ===== Common Utility Methods =====

    /**
     * Helper method to send a chat message to the player.
     * This method is used by tab implementations and subclasses.
     */
    public void sendChatMessage(String message) {
        com.quackers29.businesscraft.api.ClientHelper clientHelper = PlatformAccess.getClient();
        if (clientHelper != null) {
            Object playerObj = clientHelper.getClientPlayer();
            if (playerObj instanceof net.minecraft.client.player.LocalPlayer player) {
                player.displayClientMessage(Component.literal(message), false);
            }
        }
    }

    /**
     * Gets the menu instance. Provides protected access to coordinators.
     * 
     * @return The menu instance
     */
    public T getMenu() {
        return this.menu;
    }

    // ===== Lifecycle Management =====

    /** Runs on every way out of the screen: closing it or switching with {@code setScreen}. */
    @Override
    public void removed() {
        lifecycle.removed(() -> {
            try {
                saveActiveTab();
                activePopup = null;
                performAdditionalCleanup();
            } catch (Exception e) {
                LOGGER.error("Error during screen cleanup", e);
            }
        });
        super.removed();
    }

    /**
     * Template method for subclasses to perform additional cleanup.
     */
    protected abstract void performAdditionalCleanup();
}
