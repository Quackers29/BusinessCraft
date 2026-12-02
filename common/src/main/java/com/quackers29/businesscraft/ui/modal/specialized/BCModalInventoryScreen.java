package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.menu.TradeMenu;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.ui.util.InventoryRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;

import java.util.function.Consumer;
import java.util.function.BiFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.quackers29.businesscraft.ui.managers.TownDataCacheManager;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;

/**
 * A modal inventory screen for inventory-based trade interactions
 * within a modal overlay, rather than opening a separate screen.
 */
public class BCModalInventoryScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    private static final Logger LOGGER = LoggerFactory.getLogger(BCModalInventoryScreen.class);

    // Screen properties
    private final Screen parentScreen;
    private final Consumer<BCModalInventoryScreen<T>> onCloseCallback;

    // Colors (with defaults)
    private int backgroundColor = com.quackers29.businesscraft.ui.theme.UiTheme.PANEL;
    private int borderColor = com.quackers29.businesscraft.ui.theme.UiTheme.BORDER;
    private int titleColor = com.quackers29.businesscraft.ui.theme.UiTheme.GOLD;

    // Button properties
    private Button closeButton;
    private String backButtonText = "Back";

    // Title scale factor
    private float titleScale = 1.0f;

    // Display title that can be updated (unlike the final 'title' field inherited
    // from Screen)
    private Component displayTitle;

    // InventoryType determines the layout and functionality
    public enum InventoryType {
        TRADE // Trade interface with input/output slots
    }

    private final InventoryType inventoryType;

    // Functions for special actions
    private BiFunction<BlockPos, ItemStack, Boolean> tradeFunction;

    /**
     * Constructor for the modal inventory screen
     * 
     * @param title           The title to display at the top of the screen
     * @param parentScreen    The parent screen to return to when closing
     * @param menu            The container menu for this inventory
     * @param playerInventory The player's inventory
     * @param inventoryType   The type of inventory to display
     * @param onCloseCallback Optional callback to execute when closing (can be
     *                        null)
     */
    public BCModalInventoryScreen(
            Component title,
            Screen parentScreen,
            T menu,
            Inventory playerInventory,
            InventoryType inventoryType,
            Consumer<BCModalInventoryScreen<T>> onCloseCallback) {
        super(menu, playerInventory, title);
        this.parentScreen = parentScreen;
        this.inventoryType = inventoryType;
        this.onCloseCallback = onCloseCallback;
        this.displayTitle = title; // Initialize display title with the original title

        // Move the title and inventory label off-screen to hide them (we'll draw our
        // own)
        this.titleLabelX = -9999;
        this.titleLabelY = -9999;
        this.inventoryLabelX = -9999;
        this.inventoryLabelY = -9999;

        // Adjust dimensions to match standard inventory screens
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    /**
     * Initialize the screen layout and components
     */
    @Override
    protected void init() {
        super.init();

        // Calculate button position at the bottom of our panel
        int buttonX = this.width / 2 - 50;
        int buttonY = this.topPos + this.imageHeight + 5;

        // Create close button
        this.closeButton = this.addRenderableWidget(Button.builder(
                Component.literal(backButtonText),
                button -> this.onClose())
                .pos(buttonX, buttonY)
                .size(100, 20)
                .build());
    }

    /**
     * Render the screen
     */
    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTicks) {
        // Render darkened background
        if (parentScreen != null) {
            this.renderBackground(guiGraphics);
            // Additional dark overlay for better contrast
            guiGraphics.fill(0, 0, this.width, this.height, 0xB0000000);
        }

        // First render the background container
        renderBg(guiGraphics, partialTicks, mouseX, mouseY);

        // Draw our custom title (not using AbstractContainerScreen's title)
        renderTitle(guiGraphics);

        // Draw the header separator
        guiGraphics.hLine(
                this.leftPos + 10,
                this.leftPos + this.imageWidth - 10,
                this.topPos + 25,
                borderColor);

        // Draw inventory label
        InventoryRenderer.drawLabel(guiGraphics, this.font, "Inventory",
                this.leftPos + 8, this.topPos + this.imageHeight - 94);

        // Handle foreground rendering (slots, items, etc.)
        super.renderLabels(guiGraphics, mouseX, mouseY);

        // Call the super render which will handle slot rendering
        // But skip the label rendering by moving the labels offscreen
        super.render(guiGraphics, mouseX, mouseY, partialTicks);

        // Render additional UI elements after slot rendering
        renderAdditionalElements(guiGraphics, mouseX, mouseY, partialTicks);

        // Render tooltips on top of everything
        renderTooltip(guiGraphics, mouseX, mouseY);

        // Render any custom tooltips for UI elements
        renderCustomTooltips(guiGraphics, mouseX, mouseY);
    }

    /**
     * Render our custom title
     */
    private void renderTitle(GuiGraphics guiGraphics) {
        int titleWidth = this.font.width(this.displayTitle);
        float scale = this.titleScale;

        // Adjust title position
        int titleX = (int) ((this.width / 2) - (titleWidth * scale / 2));
        int titleY = this.topPos - 22;

        // Push matrix to apply transformations
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(titleX, titleY, 0);
        guiGraphics.pose().scale(scale, scale, 1.0f);

        // Draw title with shadow
        guiGraphics.drawString(this.font, this.displayTitle, 0, 0, titleColor, true);

        // Pop matrix to restore original state
        guiGraphics.pose().popPose();
    }

    /**
     * Override the label rendering to prevent default title from showing
     */
    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // Do nothing - we'll draw our own labels
    }

    /**
     * Render additional UI elements based on inventory type
     */
    private void renderAdditionalElements(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTicks) {
        if (inventoryType == InventoryType.TRADE) {
            renderTradeElements(guiGraphics, mouseX, mouseY);
        }
    }

    /**
     * Render trade-specific UI elements
     */
    private void renderTradeElements(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // Only proceed if we have a TradeMenu
        if (!(menu instanceof TradeMenu tradeMenu)) {
            return;
        }

        // Enhanced input section with better styling
        renderTradeInputSection(guiGraphics, mouseX, mouseY);

        // Enhanced output section with better styling
        renderTradeOutputSection(guiGraphics, mouseX, mouseY);

        // Enhanced trade processing area
        renderTradeProcessingArea(guiGraphics, mouseX, mouseY);

        // Trade information panel
        renderTradeInfoPanel(guiGraphics, mouseX, mouseY);
    }

    /**
     * Render the enhanced input section
     */
    private void renderTradeInputSection(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int inputX = this.leftPos + TradeMenu.SLOT_INPUT_X;
        int inputY = this.topPos + TradeMenu.SLOT_INPUT_Y;

        String inputLabel = "Sell";
        int labelWidth = this.font.width(inputLabel);
        int labelX = inputX + 8 - (labelWidth / 2);
        guiGraphics.drawString(this.font, inputLabel, labelX, inputY - 12,
                com.quackers29.businesscraft.ui.theme.UiTheme.GOLD, false);

        // Draw helpful hint below input slot - positioned below the slot
        String hintText = "Items";
        int hintWidth = this.font.width(hintText);
        int hintX = inputX + 8 - (hintWidth / 2); // Center the hint below the slot
        guiGraphics.drawString(this.font, hintText, hintX, inputY + 18,
                com.quackers29.businesscraft.ui.theme.UiTheme.MUTED, false);
    }

    /**
     * Render the enhanced output section
     */
    private void renderTradeOutputSection(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int outputX = this.leftPos + TradeMenu.SLOT_OUTPUT_X;
        int outputY = this.topPos + TradeMenu.SLOT_OUTPUT_Y;

        String outputLabel = "Earn";
        int labelWidth = this.font.width(outputLabel);
        int labelX = outputX + 8 - (labelWidth / 2);
        guiGraphics.drawString(this.font, outputLabel, labelX, outputY - 12,
                com.quackers29.businesscraft.ui.theme.UiTheme.ON_BG, false);

        // Draw helpful hint below output slot - positioned below the slot
        String hintText = "Currency";
        TradingViewModel vm = getTradingViewModel();
        if (vm != null) {
            hintText = vm.getCurrencyName();
        }
        int hintWidth = this.font.width(hintText);
        int hintX = outputX + 8 - (hintWidth / 2); // Center the hint below the slot
        guiGraphics.drawString(this.font, hintText, hintX, outputY + 18,
                com.quackers29.businesscraft.ui.theme.UiTheme.MUTED, false);
    }

    /**
     * Render the enhanced trade processing area
     */
    private void renderTradeProcessingArea(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        boolean isTradeButtonHovered = isMouseOverTradeButton(mouseX, mouseY);
        renderEnhancedTradeButton(guiGraphics, tradeButtonX(), tradeButtonY(), isTradeButtonHovered);
    }

    /**
     * Render enhanced trade button with better styling and animation
     */
    private void renderEnhancedTradeButton(GuiGraphics guiGraphics, int x, int y, boolean isHovered) {
        // Check if there are items ready to trade for animation
        boolean hasItemsToTrade = false;
        if (menu instanceof TradeMenu tradeMenu) {
            hasItemsToTrade = !tradeMenu.getSlot(0).getItem().isEmpty();
        }

        int buttonWidth = tradeButtonWidth();
        int buttonHeight = tradeButtonHeight();
        int buttonColor = !hasItemsToTrade
                ? com.quackers29.businesscraft.ui.theme.UiTheme.BUTTON
                : (isHovered ? com.quackers29.businesscraft.ui.theme.UiTheme.BUTTON_HOVER
                        : com.quackers29.businesscraft.ui.theme.UiTheme.ON_BG);
        int labelColor = !hasItemsToTrade
                ? com.quackers29.businesscraft.ui.theme.UiTheme.MUTED
                : com.quackers29.businesscraft.ui.theme.UiTheme.ON_FG;

        guiGraphics.fill(x, y, x + buttonWidth, y + buttonHeight, buttonColor);
        InventoryRenderer.drawBorder(guiGraphics, x, y, buttonWidth, buttonHeight,
                com.quackers29.businesscraft.ui.theme.UiTheme.LINE, 1);

        String buttonText = "TRADE";
        int textWidth = this.font.width(buttonText);
        int textX = x + (buttonWidth - textWidth) / 2;
        int textY = y + (buttonHeight - 8) / 2;
        guiGraphics.drawString(this.font, buttonText, textX, textY, labelColor, false);
    }

    private int tradeButtonWidth() {
        return com.quackers29.businesscraft.ui.theme.UiTheme.buttonWidth(this.font.width("TRADE"));
    }

    private int tradeButtonHeight() {
        return com.quackers29.businesscraft.ui.theme.UiTheme.BUTTON_HEIGHT;
    }

    private int tradeButtonX() {
        return this.leftPos + 88 - tradeButtonWidth() / 2;
    }

    private int tradeButtonY() {
        return this.topPos + 65;
    }

    /**
     * Render enhanced trade information panel with status indicator
     */
    private void renderTradeInfoPanel(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // Get current input item for rate calculation
        ItemStack inputStack = ItemStack.EMPTY;
        if (menu instanceof TradeMenu tradeMenu) {
            inputStack = tradeMenu.getSlot(0).getItem();
        }

        // Draw info panel background with dynamic color based on trade readiness
        int panelX = this.leftPos + 8;
        int panelY = this.topPos + 8;
        int panelWidth = 160;
        int panelHeight = 20;

        boolean hasItemsToTrade = !inputStack.isEmpty();
        int panelBgColor = hasItemsToTrade ? 0x80004400 : 0x60000000;
        int borderColor = hasItemsToTrade ? 0xFF448822 : 0xFF666666;

        guiGraphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, panelBgColor);
        InventoryRenderer.drawBorder(guiGraphics, panelX, panelY, panelWidth, panelHeight, borderColor, 1);

        // Draw status indicator
        int indicatorX = panelX + panelWidth - 12;
        int indicatorY = panelY + 6;
        int indicatorSize = 8;

        if (hasItemsToTrade) {
            // Green ready indicator with pulse
            long time = System.currentTimeMillis();
            float pulse = 0.8f + 0.2f * (float) Math.sin(time * 0.008);
            int pulseAlpha = (int) (255 * pulse);
            guiGraphics.fill(indicatorX, indicatorY, indicatorX + indicatorSize, indicatorY + indicatorSize,
                    (pulseAlpha << 24) | 0x00FF00);
        } else {
            // Gray not ready indicator
            guiGraphics.fill(indicatorX, indicatorY, indicatorX + indicatorSize, indicatorY + indicatorSize,
                    0xFF666666);
        }

        // Display trade rate information
        if (hasItemsToTrade) {
            String itemName = inputStack.getHoverName().getString();
            int itemCount = inputStack.getCount();

            // Default values
            int earnings = 0;
            String currencyName = "Emeralds";

            TradingViewModel vm = getTradingViewModel();
            if (vm != null) {
                currencyName = vm.getCurrencyName();
                com.quackers29.businesscraft.economy.ResourceType type = com.quackers29.businesscraft.economy.ResourceRegistry
                        .getFor(inputStack.getItem());
                if (type != null) {
                    var info = vm.getResourceInfo().get(type.getId());
                    if (info != null) {
                        float totalValue = itemCount * info.pricePerUnit();
                        earnings = (int) totalValue;
                    }
                } else {
                    // Fallback for unregistered items (shouldn't really happen if filter works)
                    // or maybe default logic
                    earnings = itemCount; // 1:1 fallback?
                }
            } else {
                // Fallback to legacy if no VM
                earnings = Math.max(1, itemCount / 10);
            }

            // Shorten item name to fit better
            String shortName = itemName.length() > 6 ? itemName.substring(0, 6) + "..." : itemName;
            String rateText = String.format("%d %s = %d %s",
                    itemCount, shortName, earnings, currencyName);

            // Draw just the trade rate text
            guiGraphics.drawString(this.font, rateText, panelX + 4, panelY + 6, 0xFFFFFFFF, false);
        } else {
            guiGraphics.drawString(this.font, "Add items to sell",
                    panelX + 4, panelY + 6, 0xFFAAAAAA, false);
        }
    }

    private TradingViewModel getTradingViewModel() {
        // Try to get from static cache first (primary sync mechanism)
        TradingViewModel vm = TownDataCacheManager.getTradingViewModel();
        if (vm != null)
            return vm;

        if (this.minecraft != null && this.minecraft.level != null && menu instanceof TradeMenu tradeMenu) {
            if (this.minecraft.level
                    .getBlockEntity(tradeMenu.getTownBlockPos()) instanceof TownInterfaceEntity townEntity) {
                return TownDataCacheManager.getTradingViewModel();
            }
        }
        return null;
    }

    /**
     * Check if mouse is over the enhanced trade button
     */
    private boolean isMouseOverTradeButton(int mouseX, int mouseY) {
        int buttonX = tradeButtonX();
        int buttonY = tradeButtonY();
        int buttonWidth = tradeButtonWidth();
        int buttonHeight = tradeButtonHeight();

        return mouseX >= buttonX && mouseX < buttonX + buttonWidth &&
                mouseY >= buttonY && mouseY < buttonY + buttonHeight;
    }

    /**
     * Render custom tooltips for UI elements
     */
    private void renderCustomTooltips(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // For trade screen, add enhanced tooltip for the trade button
        if (this.inventoryType == InventoryType.TRADE && isMouseOverTradeButton(mouseX, mouseY)) {
            ItemStack inputStack = ItemStack.EMPTY;
            if (menu instanceof TradeMenu tradeMenu) {
                inputStack = tradeMenu.getSlot(0).getItem();
            }

            if (!inputStack.isEmpty()) {
                int itemCount = inputStack.getCount();
                int earnings = 0;
                String currencyName = "Emeralds";

                TradingViewModel vm = getTradingViewModel();
                float pricePerUnit = 0;
                String statusText = "Unknown Item";
                String stockDisplay = "???";
                boolean isRegistered = false;

                if (vm != null) {
                    currencyName = vm.getCurrencyName();

                    // Unified ID Lookup Logic
                    String resourceId = null;
                    com.quackers29.businesscraft.economy.ResourceType type = com.quackers29.businesscraft.economy.ResourceRegistry
                            .getFor(inputStack.getItem());

                    if (type != null) {
                        resourceId = type.getId();
                    } else {
                        resourceId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(inputStack.getItem())
                                .toString();
                    }

                    if (resourceId != null) {
                        var info = vm.getResourceInfo().get(resourceId);
                        if (info != null) {
                            isRegistered = true;
                            pricePerUnit = info.pricePerUnit();
                            earnings = (int) (itemCount * pricePerUnit);
                            stockDisplay = info.stockDisplay();
                            statusText = info.statusText();
                        }
                    }
                }

                if (!isRegistered) {
                    // Legacy fallback if not found in VM
                    earnings = itemCount; // 1:1 fallback
                    pricePerUnit = 1.0f;
                    statusText = "Unregistered Item (1:1)";
                }

                // Fallback tooltip if VM or info is missing
                String tooltipText = String.format("Action: Sell %s\n\n" +
                        "Get: %d %s\n" +
                        "Rate: %.2f %s/item\n" +
                        "Town Stock: %s\n" +
                        "Status: %s",
                        inputStack.getHoverName().getString(),
                        earnings, currencyName,
                        pricePerUnit, currencyName,
                        stockDisplay,
                        statusText);

                java.util.List<Component> tooltipComponents = new java.util.ArrayList<>();
                for (String line : tooltipText.split("\n")) {
                    tooltipComponents.add(Component.literal(line));
                }
                guiGraphics.renderComponentTooltip(this.font, tooltipComponents, mouseX, mouseY);
            } else {
                guiGraphics.renderTooltip(this.font, Component.literal("Add items to sell"), mouseX, mouseY);
            }
        }
    }

    /**
     * Draw the background of the inventory screen
     */
    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTicks, int mouseX, int mouseY) {
        // Draw Minecraft-style dark panel background with a semi-transparent overlay
        int x = this.leftPos;
        int y = this.topPos;
        int width = this.imageWidth;
        int height = this.imageHeight;

        // Draw panel background (darker, more opaque)
        guiGraphics.fill(x, y, x + width, y + height, backgroundColor);

        // Draw panel border
        guiGraphics.hLine(x, x + width - 1, y, borderColor);
        guiGraphics.hLine(x, x + width - 1, y + height - 1, borderColor);
        guiGraphics.vLine(x, y, y + height - 1, borderColor);
        guiGraphics.vLine(x + width - 1, y, y + height - 1, borderColor);

        // Draw custom backgrounds for specific inventory types
        if (inventoryType == InventoryType.TRADE) {
            renderTradeBackground(guiGraphics, mouseX, mouseY);
        }

        // Draw player inventory background and slot borders
        renderPlayerInventorySlots(guiGraphics);
    }

    /**
     * Render the player inventory slots with clear borders
     */
    private void renderPlayerInventorySlots(GuiGraphics guiGraphics) {
        // Player inventory area starts at y = imageHeight - 94 typically

        // Constants for player inventory layout
        final int HOTBAR_Y = this.topPos + this.imageHeight - 24;
        final int INVENTORY_Y = this.topPos + this.imageHeight - 84;
        final int SLOT_SIZE = 18; // Standard slot size
        final int SLOTS_PER_ROW = 9;

        // Draw background for main inventory (3 rows x 9 slots)
        guiGraphics.fill(
                this.leftPos + 7,
                INVENTORY_Y + 1,
                this.leftPos + 7 + SLOTS_PER_ROW * SLOT_SIZE + 2,
                INVENTORY_Y + 1 + 3 * SLOT_SIZE,
                0x50000000 // Semi-transparent dark background
        );

        // Draw background for hotbar (1 row x 9 slots)
        guiGraphics.fill(
                this.leftPos + 7,
                HOTBAR_Y - 1,
                this.leftPos + 7 + SLOTS_PER_ROW * SLOT_SIZE + 2,
                HOTBAR_Y - 1 + SLOT_SIZE + 2,
                0x50000000 // Semi-transparent dark background
        );

        // Draw border around hotbar
        InventoryRenderer.drawBorder(guiGraphics,
                this.leftPos + 7,
                HOTBAR_Y - 1,
                SLOTS_PER_ROW * SLOT_SIZE + 2,
                SLOT_SIZE + 2,
                InventoryRenderer.INVENTORY_BORDER_COLOR,
                1);

        // Draw individual slot borders for main inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < SLOTS_PER_ROW; col++) {
                int x = this.leftPos + 8 + col * SLOT_SIZE;
                int y = INVENTORY_Y + 2 + row * SLOT_SIZE;

                // Draw individual slot
                InventoryRenderer.drawSlot(guiGraphics, x, y, 0x30FFFFFF, 0xFFAAAAAA);
            }
        }

        // Draw individual slot borders for hotbar
        for (int col = 0; col < SLOTS_PER_ROW; col++) {
            int x = this.leftPos + 8 + col * SLOT_SIZE;
            int y = HOTBAR_Y;

            // Draw individual slot with slightly different color to show it's the hotbar
            InventoryRenderer.drawSlot(guiGraphics, x, y, 0x30FFFFFF, 0xFFBBBBBB);
        }
    }

    /**
     * Render trade-specific background elements
     */
    private void renderTradeBackground(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // Only proceed if we have a TradeMenu
        if (!(menu instanceof TradeMenu)) {
            return;
        }

        // Draw enhanced input slot with blue theme
        int inputX = this.leftPos + TradeMenu.SLOT_INPUT_X;
        int inputY = this.topPos + TradeMenu.SLOT_INPUT_Y;
        InventoryRenderer.drawSlot(guiGraphics, inputX, inputY, 0x60336699, 0xFF4477BB);

        // Add subtle glow around input slot
        guiGraphics.fill(inputX - 2, inputY - 2, inputX + 18, inputY + 18, 0x20336699);

        // Draw enhanced output slot with green theme
        int outputX = this.leftPos + TradeMenu.SLOT_OUTPUT_X;
        int outputY = this.topPos + TradeMenu.SLOT_OUTPUT_Y;
        InventoryRenderer.drawSlot(guiGraphics, outputX, outputY, 0x60669933, 0xFF77BB44);

        // Add subtle glow around output slot
        guiGraphics.fill(outputX - 2, outputY - 2, outputX + 18, outputY + 18, 0x20669933);

        // Draw connecting flow line between slots
        renderTradeFlowLine(guiGraphics, inputX + 16, inputY + 8, outputX, outputY + 8);
    }

    /**
     * Render a flowing connection line between input and output with animation
     */
    private void renderTradeFlowLine(GuiGraphics guiGraphics, int startX, int startY, int endX, int endY) {
        // Check if there are items to trade for flow animation
        boolean hasItemsToTrade = false;
        if (menu instanceof TradeMenu tradeMenu) {
            hasItemsToTrade = !tradeMenu.getSlot(0).getItem().isEmpty();
        }

        // Draw main flow line with different opacity based on trade readiness
        int lineOpacity = hasItemsToTrade ? 0xC0DDDDDD : 0x60DDDDDD;
        guiGraphics.fill(startX, startY - 1, endX, startY + 1, lineOpacity);

        // Add animated flow particles
        if (hasItemsToTrade) {
            long time = System.currentTimeMillis();
            int particleSpacing = 12;
            float animationOffset = (time * 0.01f) % particleSpacing;

            for (float x = startX + 4 + animationOffset; x < endX - 4; x += particleSpacing) {
                int particleX = (int) x;

                // Create flowing particle effect with varying opacity
                float distanceFromStart = (particleX - startX) / (float) (endX - startX);
                int particleAlpha = (int) (255 * (0.5f + 0.5f * Math.sin(time * 0.01 + distanceFromStart * 6)));
                int particleColor = (particleAlpha << 24) | 0xFFFFFF;

                guiGraphics.fill(particleX, startY - 1, particleX + 2, startY + 1, particleColor);
            }
        } else {
            // Static particles when no items to trade
            int particleSpacing = 12;
            for (int x = startX + 6; x < endX - 4; x += particleSpacing) {
                guiGraphics.fill(x, startY - 1, x + 1, startY + 1, 0x80AAAAAA);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Check if trade button was clicked (for trade screen only)
        if (button == 0 && this.inventoryType == InventoryType.TRADE
                && isMouseOverTradeButton((int) mouseX, (int) mouseY)) {
            // Process the trade
            processTrade();

            // Play a click sound
            playClickSound();
            return true;
        }

        // Let AbstractContainerScreen handle normal inventory interactions
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /**
     * Process a trade action with enhanced feedback
     */
    private boolean processTrade() {
        // Only proceed if we have a TradeMenu
        if (!(menu instanceof TradeMenu tradeMenu)) {
            return false;
        }

        // Check if there's an item to trade
        ItemStack inputStack = tradeMenu.getSlot(0).getItem();
        if (inputStack.isEmpty()) {
            // Play error sound and show message
            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.displayClientMessage(
                        Component.literal("Add items first!"), true);
            }
            return false;
        }

        // Calculate trade value for feedback
        int itemCount = inputStack.getCount();
        int emeraldsEarned = Math.max(1, itemCount / 10);
        String itemName = inputStack.getHoverName().getString();

        boolean success = tradeMenu.processTrade();
        if (success) {
            playClickSound();

            // Show success message
            if (this.minecraft != null && this.minecraft.player != null) {
                String message = String.format("Trade Complete! Got %d emerald%s",
                        emeraldsEarned, emeraldsEarned == 1 ? "" : "s");
                this.minecraft.player.displayClientMessage(Component.literal(message), true);
            }
        } else {
            // Show error message
            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.displayClientMessage(
                        Component.literal("Trade failed! Town doesn't want this."), true);
            }
        }
        return success;
    }

    /**
     * Play a button click sound for feedback
     */
    private void playClickSound() {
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

    /**
     * Set the trade function for processing trades
     */
    public BCModalInventoryScreen<T> withTradeFunction(BiFunction<BlockPos, ItemStack, Boolean> tradeFunction) {
        this.tradeFunction = tradeFunction;
        return this;
    }

    /**
     * Customize the back button text
     */
    public BCModalInventoryScreen<T> withBackButtonText(String text) {
        this.backButtonText = text;
        return this;
    }

    /**
     * Customize the title scale
     */
    public BCModalInventoryScreen<T> withTitleScale(float scale) {
        this.titleScale = scale;
        return this;
    }

    /**
     * Called when the screen is closed
     */
    @Override
    public void onClose() {
        // Execute callback BEFORE switching screens to preserve state
        if (this.onCloseCallback != null) {
            this.onCloseCallback.accept(this);
        }

        // Return to parent screen AFTER callback executes
        this.minecraft.setScreen(this.parentScreen);
    }

    /**
     * Determine whether the game should be paused when this screen is displayed
     */
    @Override
    public boolean isPauseScreen() {
        // Don't pause the game when this screen is open
        return false;
    }

    /**
     * Create a trade inventory screen
     */
    public static <T extends AbstractContainerMenu> BCModalInventoryScreen<T> createTradeScreen(
            Component title,
            Screen parentScreen,
            T menu,
            Inventory playerInventory,
            Consumer<BCModalInventoryScreen<T>> onCloseCallback) {

        return new BCModalInventoryScreen<>(
                title,
                parentScreen,
                menu,
                playerInventory,
                InventoryType.TRADE,
                onCloseCallback)
                .withBackButtonText("Back")
                .withTitleScale(1.0f);
    }
}
