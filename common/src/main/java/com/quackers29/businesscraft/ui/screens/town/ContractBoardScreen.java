package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.contract.Contract;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModel;
import com.quackers29.businesscraft.menu.ContractBoardMenu;
import com.quackers29.businesscraft.network.packets.ui.RequestContractListPacket;
import com.quackers29.businesscraft.ui.grid.UIGridBuilder;
import com.quackers29.businesscraft.ui.managers.TownDataCacheManager;
import com.quackers29.businesscraft.ui.util.InventoryRenderer;
import com.quackers29.businesscraft.ui.util.Pagination;
import com.quackers29.businesscraft.ui.util.ScreenNavigationHelper;
import com.quackers29.businesscraft.ui.util.UiButtonIds;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

public class ContractBoardScreen extends AbstractContainerScreen<ContractBoardMenu> {

    // Layout constants - copied from PaymentBoardScreen
    private static final int SECTION_PADDING = 8;
    private static final int INNER_PADDING = 6;
    private static final int ELEMENT_SPACING = 20;
    private static final int HEADER_HEIGHT = 35;
    private static final int BACK_BUTTON_X = SECTION_PADDING;
    private static final int BACK_BUTTON_Y = SECTION_PADDING;
    private static final int BACK_BUTTON_WIDTH = com.quackers29.businesscraft.ui.theme.UiTheme.BACK_SIZE;
    private static final int BACK_BUTTON_HEIGHT = 20;
    private static final int CONTRACT_GRID_X = SECTION_PADDING + 12;
    private static final int CONTRACT_GRID_Y = HEADER_HEIGHT + ELEMENT_SPACING;
    private static final int CONTRACT_GRID_WIDTH = 300;
    private static final int CONTRACT_GRID_HEIGHT = 140;
    private static final int TAB_BUTTON_Y = 22; // Below header
    private static final int TAB_WIDTH = 80;
    private static final int TAB_HEIGHT = 20;
    private static final int PAGE_BUTTON_Y = CONTRACT_GRID_Y + CONTRACT_GRID_HEIGHT + INNER_PADDING + 9;
    private static final int PAGE_BUTTON_WIDTH = 60;
    private static final int PAGE_BUTTON_HEIGHT = com.quackers29.businesscraft.ui.theme.UiTheme.BUTTON_HEIGHT;

    // Tab state: 0=Auction, 1=Active, 2=History
    private int selectedTab = 0;
    private static final String[] TAB_NAMES = {"auction", "active", "history"};
    private boolean showAllHistory = false; // For history tab: show all vs last 50

    private UIGridBuilder contractGrid;
    // Phase 5: Use view-models instead of raw Contract objects
    private List<ContractSummaryViewModel> currentContracts = new ArrayList<>();
    private int currentPage = 0;
    private int totalCount = 0;
    private int serverPageSize = 0;
    private boolean hasMore = false;
    private long lastCacheCheck = 0;
    private static final long CACHE_CHECK_INTERVAL = 500; // ms
    private long lastServerRefresh = 0;
    private static final long SERVER_REFRESH_INTERVAL = 3000; // Request fresh data every 3 seconds

    // Colors from PaymentBoardScreen
    private static final int HEADER_COLOR = com.quackers29.businesscraft.ui.theme.UiTheme.GOLD;
    private static final int SECTION_BG_COLOR = com.quackers29.businesscraft.ui.theme.UiTheme.SECTION;
    private static final int TEXT_COLOR = com.quackers29.businesscraft.ui.theme.UiTheme.TEXT;

    public ContractBoardScreen(ContractBoardMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 340;
        this.imageHeight = 240;
        this.titleLabelX = BACK_BUTTON_X + BACK_BUTTON_WIDTH + 6;
        this.titleLabelY = SECTION_PADDING + 4;
        this.inventoryLabelY = 300; // Hide inventory label
    }

    @Override
    protected void init() {
        super.init();
        createContractGrid(); // Init grid early
        // Phase 5: Request initial contract list from server
        requestContractList();
    }

    /**
     * Phase 5: Request contract list from server for current tab and page.
     * For history tab, passes showAllHistory flag to control pagination.
     */
    private void requestContractList() {
        String tabName = TAB_NAMES[selectedTab];
        boolean showAll = (selectedTab == 2) && showAllHistory; // Only applies to history tab
        PlatformAccess.getNetworkMessages().sendToServer(
                new RequestContractListPacket(tabName, currentPage, pageSize(), showAll));
    }

    /**
     * Phase 5: Check cache for updated contract data (called each frame).
     * Uses throttling to avoid excessive checks.
     * Also periodically requests fresh data from server to catch bid updates.
     */
    private void updateContractData() {
        long now = System.currentTimeMillis();
        
        // Periodically request fresh data from server to ensure we see bid updates
        if (now - lastServerRefresh >= SERVER_REFRESH_INTERVAL) {
            lastServerRefresh = now;
            requestContractList();
        }
        
        if (now - lastCacheCheck < CACHE_CHECK_INTERVAL) {
            return;
        }
        lastCacheCheck = now;

        String tabName = TAB_NAMES[selectedTab];
        TownDataCacheManager.ContractListCache cache = TownDataCacheManager.getContractListCache(tabName);
        // A cached answer for another page is stale; wait for the one that was asked for.
        if (cache == null || cache.page != currentPage) {
            return;
        }
        if (!cache.contracts.equals(currentContracts) || cache.totalCount != totalCount
                || cache.pageSize != serverPageSize) {
            currentContracts = new ArrayList<>(cache.contracts);
            totalCount = cache.totalCount;
            serverPageSize = cache.pageSize;
            hasMore = cache.hasMore;
            int clamped = Pagination.clampPage(currentPage, totalCount, serverPageSize);
            if (clamped != currentPage) {
                showPage(clamped);
            } else {
                updateContractGrid();
            }
        }
    }

    private void showPage(int page) {
        currentPage = page;
        currentContracts.clear();
        lastCacheCheck = 0;
        requestContractList();
        if (contractGrid != null) {
            contractGrid.setVerticalScrollOffset(0);
        }
        updateContractGrid();
    }

    /** Auction and Active are paged. History uses "Show All" instead. */
    private int pageCount() {
        return selectedTab == 2 ? 1 : Pagination.pageCount(totalCount, serverPageSize > 0 ? serverPageSize : pageSize());
    }

    private int pageButtonX(boolean next) {
        int x = (width - imageWidth) / 2;
        return next ? x + CONTRACT_GRID_X + CONTRACT_GRID_WIDTH - PAGE_BUTTON_WIDTH : x + CONTRACT_GRID_X;
    }

    private boolean isMouseOverPageButton(int mx, int my, boolean next) {
        int top = (height - imageHeight) / 2 + PAGE_BUTTON_Y;
        int left = pageButtonX(next);
        return mx >= left && mx < left + PAGE_BUTTON_WIDTH && my >= top && my < top + PAGE_BUTTON_HEIGHT;
    }

    private void renderPageControls(GuiGraphics g, int x, int y, int mx, int my) {
        int pages = pageCount();
        if (pages <= 1) {
            return;
        }
        renderPageButton(g, y, mx, my, false, "< Prev", currentPage > 0);
        renderPageButton(g, y, mx, my, true, "Next >", currentPage < pages - 1);
        String label = "Page " + (currentPage + 1) + " / " + pages;
        g.drawString(font, label, x + CONTRACT_GRID_X + (CONTRACT_GRID_WIDTH - font.width(label)) / 2,
                y + PAGE_BUTTON_Y + (PAGE_BUTTON_HEIGHT - 8) / 2, TEXT_COLOR, false);
    }

    private void renderPageButton(GuiGraphics g, int y, int mx, int my, boolean next, String label, boolean enabled) {
        if (enabled) {
            InventoryRenderer.drawButton(g, pageButtonX(next), y + PAGE_BUTTON_Y, PAGE_BUTTON_WIDTH,
                    PAGE_BUTTON_HEIGHT, label, font, isMouseOverPageButton(mx, my, next));
            return;
        }
        int left = pageButtonX(next);
        g.fill(left, y + PAGE_BUTTON_Y, left + PAGE_BUTTON_WIDTH, y + PAGE_BUTTON_Y + PAGE_BUTTON_HEIGHT,
                com.quackers29.businesscraft.ui.theme.UiTheme.BUTTON_DISABLED);
        g.drawString(font, label, left + (PAGE_BUTTON_WIDTH - font.width(label)) / 2,
                y + PAGE_BUTTON_Y + (PAGE_BUTTON_HEIGHT - 8) / 2,
                com.quackers29.businesscraft.ui.theme.UiTheme.BUTTON_DISABLED_TEXT, false);
    }

    /**
     * @deprecated Use view-model based updateContractData() instead.
     * Kept for backwards compatibility with old ContractSyncPacket.
     */
    @Deprecated
    public void updateContracts(List<Contract> contracts) {
        menu.setContracts(contracts);
        // Note: This legacy method is no longer used for display.
        // The screen now uses ContractSummaryViewModel from cache.
    }

    private void createContractGrid() {
        contractGrid = UIGridBuilder
                .create(CONTRACT_GRID_X, CONTRACT_GRID_Y + 5, CONTRACT_GRID_WIDTH - 8, CONTRACT_GRID_HEIGHT - 6, 4)
                .withRowHeight(18)
                .withSpacing(8, 2)
                .drawBackground(false)
                .drawBorder(false)
                .withVerticalScrollAuto(true);
        updateContractGrid();
    }

    private void updateContractGrid() {
        if (contractGrid == null) {
            createContractGrid();
            return;
        }
        contractGrid.clearElements();
        // Phase 5: Data is already filtered/sorted by server
        contractGrid.updateTotalRows(currentContracts.size());
        populateGrid(currentContracts);
    }

    // Phase 5: filterContractsByTab() REMOVED - server now handles filtering

    /**
     * Phase 5: Populate grid using ContractSummaryViewModel (server-calculated display strings).
     * Visual layout preserved from original - context-aware action buttons.
     */
    private void populateGrid(List<ContractSummaryViewModel> contracts) {
        for (int i = 0; i < contracts.size(); i++) {
            ContractSummaryViewModel vm = contracts.get(i);

            // Col 0: Icon with tooltip
            ItemStack icon = getResourceIcon(vm.getResourceId());
            long quantity = vm.getQuantity();
            String tooltip = buildContractTooltip(vm);

            contractGrid.addItemWithTooltip(i, 0, icon.getItem(), (int) quantity, tooltip, null);

            // Col 1: Town Name
            String townName = vm.getIssuerTownName();
            if (townName == null) townName = "Unknown";
            contractGrid.addLabelWithTooltip(i, 1, townName, tooltip, TEXT_COLOR);

            // Col 2: Time display (server-calculated, no client System.currentTimeMillis())
            String timeDisplay = vm.getTimeRemainingDisplay();
            contractGrid.addLabel(i, 2, timeDisplay, TEXT_COLOR);

            // Col 3: Action button - context-aware
            final UUID contractId = vm.getContractId();
            String buttonText;
            String buttonTooltip;
            int buttonColor;
            
            if (selectedTab == 0) {
                // Auction tab - players view auctions, only towns can bid
                buttonText = "View";
                buttonTooltip = "View auction details";
                buttonColor = com.quackers29.businesscraft.ui.theme.UiTheme.BUTTON;
            } else if (selectedTab == 1) {
                // Active tab - show courier status
                if (vm.canAcceptCourier()) {
                    buttonText = "Courier";
                    buttonTooltip = "View courier job details";
                    buttonColor = com.quackers29.businesscraft.ui.theme.UiTheme.BUTTON;
                } else {
                    buttonText = "Delivering";
                    buttonTooltip = "View delivery progress";
                    buttonColor = com.quackers29.businesscraft.ui.theme.UiTheme.BUTTON;
                }
            } else {
                // History tab
                buttonText = "View";
                buttonTooltip = "View contract details";
                buttonColor = com.quackers29.businesscraft.ui.theme.UiTheme.BUTTON;
            }
            
            String buttonId = (selectedTab == 0) ? UiButtonIds.CONTRACT_VIEW : null;
            contractGrid.addButtonWithTooltip(i, 3, buttonId, buttonText, buttonTooltip,
                    (Consumer<Void>) v -> openContractDetails(contractId), buttonColor);
        }

        // Show "Show All History" button for history tab when there are more contracts
        if (selectedTab == 2 && hasMore && !showAllHistory) {
            int lastRow = contracts.size();
            contractGrid.updateTotalRows(lastRow + 1);
            contractGrid.addButtonWithTooltip(lastRow, 1, "Show All",
                    "Show all " + totalCount + " contracts (currently showing " + historyLimit() + ")",
                    (Consumer<Void>) v -> showAllHistoryContracts(), com.quackers29.businesscraft.ui.theme.UiTheme.BUTTON);
        }

        if (contracts.isEmpty()) {
            contractGrid.addLabel(0, 1, "No contracts", 0xFF808080);
        }
    }

    /**
     * Phase 6: Show all history contracts (instead of paginated "Load More").
     * Sets showAllHistory flag and requests all contracts from server.
     */
    private void showAllHistoryContracts() {
        showAllHistory = true;
        currentPage = 0;
        requestContractList();
    }

    /**
     * Phase 5: Build tooltip from view-model (server-calculated data).
     */
    private String buildContractTooltip(ContractSummaryViewModel vm) {
        StringBuilder sb = new StringBuilder();
        sb.append(vm.getIssuerTownName()).append(" selling ");
        sb.append(vm.getQuantity()).append(" ").append(vm.getResourceId());
        sb.append("\nPrice: ").append(vm.getPriceDisplay());
        sb.append("\nHighest Bid: ").append(vm.getHighestBidDisplay());
        sb.append("\nStatus: ").append(vm.getStatusDisplay());
        return sb.toString();
    }

    /**
     * Phase 5: Get resource icon from resource ID (used by view-model).
     */
    private ItemStack getResourceIcon(String resourceId) {
        if (resourceId == null || resourceId.isEmpty()) {
            return new ItemStack(Items.BARRIER);
        }

        // Look up resource from ResourceRegistry dynamically
        ItemStack stack;
        com.quackers29.businesscraft.economy.ResourceType resourceType =
                com.quackers29.businesscraft.economy.ResourceRegistry.get(resourceId);

        if (resourceType != null) {
            // Get the canonical item for this resource
            ResourceLocation itemId = resourceType.getCanonicalItemId();
            Object itemObj = PlatformAccess.getRegistry().getItem(itemId);
            if (itemObj instanceof net.minecraft.world.item.Item item && item != Items.AIR) {
                stack = new ItemStack(item);
            } else {
                stack = new ItemStack(Items.BARRIER);
            }
        } else {
            // Try direct item lookup as fallback
            try {
                ResourceLocation loc = new ResourceLocation(resourceId);
                net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.get(loc);
                if (item != Items.AIR) {
                    stack = new ItemStack(item);
                } else {
                    stack = new ItemStack(Items.BARRIER);
                }
            } catch (Exception e) {
                stack = new ItemStack(Items.BARRIER);
            }
        }

        return stack;
    }

    // Legacy methods removed - tooltip/details now built from view-model

    private int pageSize() {
        return Math.max(1, com.quackers29.businesscraft.config.ConfigLoader.contractPageSize);
    }

    private int historyLimit() {
        return Math.max(1, com.quackers29.businesscraft.config.ConfigLoader.contractHistoryLimit);
    }

    private boolean isMouseOverBackButton(int mx, int my) {
        int x = (width - imageWidth) / 2;
        int y = (height - imageHeight) / 2;
        return InventoryRenderer.isMouseOverElement(mx, my, x, y, BACK_BUTTON_X, BACK_BUTTON_Y, BACK_BUTTON_WIDTH,
                BACK_BUTTON_HEIGHT);
    }

    private boolean isMouseOverTab(int mx, int my, int tabIndex) {
        int x = (width - imageWidth) / 2;
        int y = (height - imageHeight) / 2;
        int tabX = x + 50 + tabIndex * (TAB_WIDTH + 4);
        return mx >= tabX && mx < tabX + TAB_WIDTH && my >= y + TAB_BUTTON_Y && my < y + TAB_BUTTON_Y + TAB_HEIGHT;
    }

    private boolean isMouseOverAnyTab(int mx, int my) {
        for (int i = 0; i < 3; i++) {
            if (isMouseOverTab(mx, my, i))
                return true;
        }
        return false;
    }

    private void playDownSound() {
        playClickSound();
    }

    private void playClickSound() {
        minecraft.getSoundManager().play(
                net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private void returnToTownInterface() {
        this.onClose();
        ScreenNavigationHelper.returnToTownInterface(this.minecraft, this.minecraft.player,
                this.menu.getTownBlockPos());
    }

    private void renderCustomTooltips(GuiGraphics g, int mx, int my) {
        // Handled by UIGridBuilder
    }

    /**
     * Phase 5: Open contract details by ID.
     * The detail screen will request full details from server.
     */
    private void openContractDetails(UUID contractId) {
        if (minecraft != null) {
            // Find the view-model to pass basic info
            ContractSummaryViewModel vm = currentContracts.stream()
                    .filter(c -> c.getContractId().equals(contractId))
                    .findFirst()
                    .orElse(null);
            if (vm != null) {
                minecraft.setScreen(new ContractDetailScreen(vm, this, selectedTab));
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        updateContractData();
        renderBackground(g);
        super.render(g, mx, my, pt);
        int sx = (width - imageWidth) / 2, sy = (height - imageHeight) / 2;
        if (contractGrid != null) {
            g.pose().pushPose();
            g.pose().translate(sx, sy, 0);
            contractGrid.render(g, mx - sx, my - sy);
            g.pose().popPose();
        }
        renderCustomTooltips(g, mx, my);
        renderTooltip(g, mx, my);
        if (isMouseOverBackButton(mx, my)) {
            g.renderTooltip(font, Component.literal("Return to Town Interface"), mx, my);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        // Do nothing to prevent "Inventory" and title from being drawn by super
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = (width - imageWidth) / 2, y = (height - imageHeight) / 2;
        g.fill(x, y, x + imageWidth, y + imageHeight, InventoryRenderer.BACKGROUND_COLOR);
        InventoryRenderer.drawBorder(g, x, y, imageWidth, imageHeight, InventoryRenderer.BORDER_COLOR, 2);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, InventoryRenderer.BACKGROUND_COLOR);
        renderHeaderSection(g, x, y, mx, my);
        renderContractSection(g, x, y);
        renderTabButtons(g, x, y, mx, my);
        renderPageControls(g, x, y, mx, my);
    }

    private void renderHeaderSection(GuiGraphics g, int x, int y, int mx, int my) {
        g.fill(x + 4, y + 4, x + imageWidth - 4, y + HEADER_HEIGHT, SECTION_BG_COLOR);
        boolean hover = isMouseOverBackButton(mx, my);
        InventoryRenderer.drawButton(g, x + BACK_BUTTON_X, y + BACK_BUTTON_Y, BACK_BUTTON_WIDTH, BACK_BUTTON_HEIGHT,
                "◀", font, hover);
        g.drawString(font, "Contracts Board", x + titleLabelX, y + titleLabelY, HEADER_COLOR);
    }

    private void renderContractSection(GuiGraphics g, int x, int y) {
        int padding = INNER_PADDING;
        int sx = x + CONTRACT_GRID_X - padding;
        int sy = y + CONTRACT_GRID_Y - padding;
        int w = CONTRACT_GRID_WIDTH + padding * 2;
        int h = CONTRACT_GRID_HEIGHT + padding * 2;
        g.fill(sx, sy, sx + w, sy + h, SECTION_BG_COLOR);
        InventoryRenderer.drawBorder(g, sx, sy, w, h, InventoryRenderer.BORDER_COLOR, 1);
    }

    private void renderTabButtons(GuiGraphics g, int x, int y, int mx, int my) {
        String[] tabNames = { "Auction", "Active", "History" };
        for (int i = 0; i < 3; i++) {
            boolean hover = isMouseOverTab(mx, my, i);
            boolean sel = i == selectedTab;
            int tabX = x + 50 + i * (TAB_WIDTH + 4); // Start after back button
            InventoryRenderer.drawButton(g, tabX, y + TAB_BUTTON_Y, TAB_WIDTH, TAB_HEIGHT, tabNames[i], font,
                    hover || sel);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (btn == 0) {
            if (isMouseOverBackButton((int) mx, (int) my)) {
                playDownSound();
                returnToTownInterface();
                return true;
            }
            if (isMouseOverAnyTab((int) mx, (int) my)) {
                int tabX = (width - imageWidth) / 2 + 50;
                int tx = (int) mx - ((width - imageWidth) / 2);
                if (tx >= 50 && tx < 50 + 3 * TAB_WIDTH + 2 * 4) {
                    int newTab = ((tx - 50) / (TAB_WIDTH + 4));
                    if (newTab != selectedTab) {
                        selectedTab = newTab;
                        showAllHistory = false; // Reset show all state on tab change
                        totalCount = 0;
                        showPage(0); // First page of the new tab
                    }
                    playDownSound();
                    return true;
                }
            }
        }
        if (btn == 0 && pageCount() > 1) {
            boolean prev = isMouseOverPageButton((int) mx, (int) my, false) && currentPage > 0;
            boolean next = isMouseOverPageButton((int) mx, (int) my, true) && currentPage < pageCount() - 1;
            if (prev || next) {
                playDownSound();
                showPage(currentPage + (next ? 1 : -1));
                return true;
            }
        }
        if (contractGrid != null) {
            int sx = (width - imageWidth) / 2;
            int sy = (height - imageHeight) / 2;
            if (contractGrid.mouseClicked((int) mx - sx, (int) my - sy, btn))
                return true;
        }
        return super.mouseClicked(mx, my, btn);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (contractGrid != null) {
            int sx = (width - imageWidth) / 2;
            int sy = (height - imageHeight) / 2;
            return contractGrid.mouseScrolled(mx - sx, my - sy, delta);
        }
        return super.mouseScrolled(mx, my, delta);
    }

    public boolean showcaseInvokeButton(String elementId) {
        return contractGrid != null && contractGrid.invokeButtonById(elementId);
    }

    public List<String> showcaseButtonIds() {
        return contractGrid == null ? List.of() : contractGrid.buttonIds();
    }

    public boolean showcaseHasAuctionContracts() {
        return selectedTab == 0 && currentContracts != null && !currentContracts.isEmpty();
    }
}
