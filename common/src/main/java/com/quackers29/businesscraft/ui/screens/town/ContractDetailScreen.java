package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.contract.viewmodel.ContractDetailViewModel;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModel;
import com.quackers29.businesscraft.network.packets.ui.BidContractPacket;
import com.quackers29.businesscraft.network.packets.ui.RequestContractDetailPacket;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.ui.managers.TownDataCacheManager;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.util.InventoryRenderer;
import com.quackers29.businesscraft.ui.util.UiTextWrap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.UUID;

public class ContractDetailScreen extends Screen {
    // Phase 5: View-model based approach
    private final ContractSummaryViewModel summaryViewModel;
    private ContractDetailViewModel detailViewModel;
    private boolean detailRequested = false;
    private long lastCacheCheck = 0;
    private static final long CACHE_CHECK_INTERVAL = 100; // ms

    private final Screen parentScreen;
    private final int tabIndex;

    private static final int WINDOW_WIDTH = 280;
    private static final int WINDOW_HEIGHT = 300;
    private int frameHeight = WINDOW_HEIGHT;

    private int visibleBids() {
        return Math.max(1, ConfigLoader.contractVisibleBids);
    }

    private void placeFrame() {
        int available = Math.max(120, this.height - 16);
        frameHeight = Math.min(available, Math.max(188, estimateHeight()));
        int y = (this.height - frameHeight) / 2;
        int footer = y + frameHeight - 28;
        for (net.minecraft.client.gui.components.events.GuiEventListener child : this.children()) {
            if (child instanceof Button button) {
                button.setY(footer);
            }
        }
    }

    private int estimateHeight() {
        int height = 48 + 15 * 7 + 48;
        if (detailViewModel != null) {
            if (detailViewModel.getDestinationTownName() != null) {
                height += 30;
            }
            var bids = detailViewModel.getBids();
            int shown = bids == null ? 1 : Math.min(visibleBids(), Math.max(1, bids.size()));
            height += shown * 12;
            if (detailViewModel.isAuctionClosed() && detailViewModel.getWinningBidderName() != null) {
                height += 120;
            }
        }
        return height;
    }

    /**
     * Phase 5: Constructor using ContractSummaryViewModel.
     * Full details will be requested from server on init.
     */
    public ContractDetailScreen(ContractSummaryViewModel viewModel, Screen parentScreen, int tabIndex) {
        super(Component.literal("Contract Details"));
        this.summaryViewModel = viewModel;
        this.detailViewModel = null;
        this.parentScreen = parentScreen;
        this.tabIndex = tabIndex;
    }

    @Override
    protected void init() {
        int x = (width - WINDOW_WIDTH) / 2;
        int y = (height - WINDOW_HEIGHT) / 2;

        // Phase 5: Request detail from server if using view-model path
        if (summaryViewModel != null && !detailRequested) {
            TownDataCacheManager.clearContractDetailCache(); // Clear old cache
            PlatformAccess.getNetworkMessages().sendToServer(
                    new RequestContractDetailPacket(summaryViewModel.getContractId()));
            detailRequested = true;
        }

        // Close button
        this.addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose())
                .bounds(x + WINDOW_WIDTH - 50, y + WINDOW_HEIGHT - 25, 40, 20)
                .build());

        if (summaryViewModel != null) {
            addViewModelButtons(x, y);
            placeFrame();
        }
    }

    /**
     * Phase 5: Add buttons based on view-model data.
     * Accept button only available if player is at the issuer (selling) town.
     */
    private void addViewModelButtons(int x, int y) {
        // Players can't bid - only towns can bid on auctions
        // Accept button is only on Active tab for courier jobs
        boolean canAcceptCourier = summaryViewModel.canAcceptCourier();
        UUID contractId = summaryViewModel.getContractId();
        UUID issuerTownId = summaryViewModel.getIssuerTownId();

        // Override with detail data if available
        if (detailViewModel != null) {
            canAcceptCourier = detailViewModel.canAcceptCourier();
        }

        // Active tab: Show Accept button for courier jobs
        if (tabIndex == 1 && canAcceptCourier) {
            // Check if player is at the issuer (selling) town
            boolean atIssuerTown = false;

            if (parentScreen instanceof ContractBoardScreen cbs) {
                net.minecraft.core.BlockPos pos = cbs.getMenu().getTownBlockPos();
                if (pos != null && net.minecraft.client.Minecraft.getInstance().level != null) {
                    net.minecraft.world.level.block.entity.BlockEntity be =
                            net.minecraft.client.Minecraft.getInstance().level.getBlockEntity(pos);
                    if (be instanceof com.quackers29.businesscraft.block.entity.TownInterfaceEntity tie) {
                        UUID currentTownId = tie.getTownId();
                        if (currentTownId != null && currentTownId.equals(issuerTownId)) {
                            atIssuerTown = true;
                        }
                    }
                }
            }

            Button acceptBtn = Button.builder(Component.literal("Accept Job"), b -> {
                PlatformAccess.getNetworkMessages().sendToServer(new BidContractPacket(contractId, 0f));
                onClose();
            })
                    .bounds(x + 10, y + WINDOW_HEIGHT - 25, 90, 20)
                    .build();

            if (!atIssuerTown) {
                acceptBtn.active = false;
                acceptBtn.setMessage(Component.literal("Wrong Town"));
            }

            this.addRenderableWidget(acceptBtn);
        }
    }

    /**
     * Phase 5: Check for detail view-model updates from server.
     */
    private void checkDetailCache() {
        if (summaryViewModel == null) return;

        long now = System.currentTimeMillis();
        if (now - lastCacheCheck < CACHE_CHECK_INTERVAL) return;
        lastCacheCheck = now;

        ContractDetailViewModel cached = TownDataCacheManager.getCachedContractDetail();
        if (cached != null && cached.getContractId().equals(summaryViewModel.getContractId())) {
            if (detailViewModel == null || !detailViewModel.equals(cached)) {
                detailViewModel = cached;
                // Reinitialize buttons if needed
                rebuildButtons();
            }
        }
    }

    /**
     * Rebuild buttons after receiving detail view-model.
     */
    private void rebuildButtons() {
        // Clear and re-add widgets
        this.clearWidgets();
        this.init();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        // Phase 5: Check for detail update
        checkDetailCache();
        placeFrame();

        renderBackground(g);

        int x = (width - WINDOW_WIDTH) / 2;
        int y = (height - frameHeight) / 2;

        // Background
        g.fill(x, y, x + WINDOW_WIDTH, y + frameHeight, InventoryRenderer.BACKGROUND_COLOR);
        InventoryRenderer.drawBorder(g, x, y, WINDOW_WIDTH, frameHeight, InventoryRenderer.BORDER_COLOR, 1);

        int titleW = font.width("Contract Details");
        g.drawString(font, "Contract Details", width / 2 - titleW / 2, y + 8, UiTheme.GOLD, false);

        if (summaryViewModel != null) {
            renderViewModelDetails(g, x, y);
        }
        super.render(g, mx, my, pt);
    }

    /**
     * Phase 5: Render contract details using view-model data.
     */
    private void renderViewModelDetails(GuiGraphics g, int x, int y) {
        int textY = y + 30;
        int labelColor = UiTheme.MUTED;
        int valueColor = 0xFFFFFFFF;
        int headerColor = UiTheme.GOLD;

        // Use detail view-model if available, otherwise fall back to summary
        boolean hasDetail = (detailViewModel != null);

        // Type
        String contractType = hasDetail ? detailViewModel.getContractType() : "sell";
        g.drawString(font, "Type:", x + 10, textY, labelColor);
        g.drawString(font, contractType.substring(0, 1).toUpperCase() + contractType.substring(1), x + 80, textY, valueColor);
        textY += 15;

        // Resource & Quantity
        String resourceId = hasDetail ? detailViewModel.getResourceId() : summaryViewModel.getResourceId();
        long quantity = hasDetail ? detailViewModel.getQuantity() : summaryViewModel.getQuantity();
        g.drawString(font, "Resource:", x + 10, textY, labelColor);
        g.drawString(font, resourceId + " x" + quantity, x + 80, textY, valueColor);
        textY += 15;

        // Seller/Issuer
        String issuerName = hasDetail ? detailViewModel.getIssuerTownName() : summaryViewModel.getIssuerTownName();
        g.drawString(font, "From:", x + 10, textY, labelColor);
        g.drawString(font, truncate(issuerName, 20), x + 80, textY, valueColor);
        textY += 15;

        // Destination & Reward (from detail only)
        if (hasDetail && detailViewModel.getDestinationTownName() != null) {
            g.drawString(font, "To:", x + 10, textY, labelColor);
            g.drawString(font, truncate(detailViewModel.getDestinationTownName(), 20), x + 80, textY, valueColor);
            textY += 15;

            if (detailViewModel.getCourierRewardDisplay() != null) {
                g.drawString(font, "Reward:", x + 10, textY, labelColor);
                g.drawString(font, detailViewModel.getCourierRewardDisplay(), x + 80, textY, UiTheme.ON_BG);
                textY += 15;
            }
        }

        // Created timestamp
        if (hasDetail) {
            g.drawString(font, "Created:", x + 10, textY, labelColor);
            g.drawString(font, detailViewModel.getCreatedDateDisplay(), x + 80, textY, valueColor);
            textY += 15;

            // Expiry timestamp
            g.drawString(font, "Expires:", x + 10, textY, labelColor);
            g.drawString(font, detailViewModel.getExpiresDateDisplay(), x + 80, textY, valueColor);
            textY += 15;
        }

        // Time Remaining
        String timeDisplay = hasDetail ? detailViewModel.getTimeRemainingDisplay() : summaryViewModel.getTimeRemainingDisplay();
        g.drawString(font, "Time Left:", x + 10, textY, labelColor);
        int timeColor = timeDisplay.equals("Expired") ? UiTheme.OFF_BG : valueColor;
        g.drawString(font, timeDisplay, x + 80, textY, timeColor);
        textY += 18;

        // Bids Section
        g.drawString(font, "Bids:", x + 10, textY, headerColor);
        textY += 12;

        if (hasDetail) {
            List<ContractDetailViewModel.BidDisplayInfo> bids = detailViewModel.getBids();
            if (bids.isEmpty()) {
                g.drawString(font, "No bids yet", x + 20, textY, UiTheme.MUTED);
                textY += 12;
            } else {
                int count = 0;
                for (ContractDetailViewModel.BidDisplayInfo bid : bids) {
                    if (count >= visibleBids() && count < bids.size()) {
                        g.drawString(font, "... +" + (bids.size() - visibleBids()) + " more",
                                x + 20, textY, UiTheme.MUTED);
                        textY += 12;
                        break;
                    }

                    String bidText = truncate(bid.bidderName(), 15) + ": " + bid.amountDisplay();
                    if (bid.isHighest()) {
                        bidText += " ⭐";
                        g.drawString(font, bidText, x + 20, textY, UiTheme.ON_BG);
                    } else {
                        g.drawString(font, bidText, x + 20, textY, valueColor);
                    }

                    textY += 12;
                    count++;
                }
            }
        } else {
            // Summary only - show highest bid info
            String highestBidDisplay = summaryViewModel.getHighestBidDisplay();
            if (highestBidDisplay.equals("No bids")) {
                g.drawString(font, "No bids yet", x + 20, textY, UiTheme.MUTED);
            } else {
                g.drawString(font, "Highest: " + highestBidDisplay + " ⭐", x + 20, textY, UiTheme.ON_BG);
            }
            textY += 12;
        }

        textY += 6;

        // Winner Section (for completed contracts)
        if (hasDetail && detailViewModel.isAuctionClosed() && detailViewModel.getWinningBidderName() != null) {
            // Draw separator line
            g.hLine(x + 10, x + WINDOW_WIDTH - 10, textY, 0xFF666666);
            textY += 8;

            g.drawString(font, "Winner:", x + 10, textY, headerColor);
            textY += 12;

            g.drawString(font, "Buyer:", x + 20, textY, labelColor);
            g.drawString(font, truncate(detailViewModel.getWinningBidderName(), 18), x + 90, textY, UiTheme.ON_BG);
            textY += 12;

            g.drawString(font, "Price:", x + 20, textY, labelColor);
            g.drawString(font, detailViewModel.getAcceptedBidDisplay(), x + 90, textY, UiTheme.ON_BG);
            textY += 15;

            // Courier Info
            g.drawString(font, "Courier Info:", x + 10, textY, headerColor);
            textY += 12;

            if (detailViewModel.getCourierRewardDisplay() != null) {
                g.drawString(font, "Reward:", x + 20, textY, labelColor);
                g.drawString(font, detailViewModel.getCourierRewardDisplay(), x + 90, textY, UiTheme.ON_BG);
                textY += 12;
            }

            g.drawString(font, "Status:", x + 20, textY, labelColor);
            if (detailViewModel.getCourierName() != null) {
                g.drawString(font, detailViewModel.getCourierName(), x + 90, textY, UiTheme.ON_BG);
                textY += 12;

                if (detailViewModel.getDeliveryProgressDisplay() != null) {
                    g.drawString(font, "Progress:", x + 20, textY, labelColor);
                    String progress = detailViewModel.getDeliveryProgressDisplay();
                    int progressColor = progress.contains("/") && progress.split("/")[0].trim().equals(progress.split("/")[1].trim())
                            ? UiTheme.ON_BG : UiTheme.GOLD;
                    g.drawString(font, progress, x + 90, textY, progressColor);
                }
            } else {
                g.drawString(font, "Waiting for Courier", x + 90, textY, UiTheme.GOLD);
            }
            textY += 12;

            // Final delivery status
            textY += 12;
            g.drawString(font, "Status:", x + 20, textY, labelColor);
            String statusDisplay = detailViewModel.getStatusDisplay();
            String status = statusDisplay.contains("Delivered") ? "Delivered ✓" : "Pending";
            int statusColor = statusDisplay.contains("Delivered") ? UiTheme.ON_BG : UiTheme.GOLD;
            g.drawString(font, status, x + 90, textY, statusColor);
        }
    }

    private String truncate(String text, int maxChars) {
        if (text == null) {
            return "";
        }
        return UiTextWrap.ellipsize(text, WINDOW_WIDTH - 100, this.font::width);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parentScreen);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        // Handle scrolling for long bid lists if needed in future
        return super.mouseScrolled(mouseX, mouseY, delta);
    }
}
