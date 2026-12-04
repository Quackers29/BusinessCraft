package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.data.cache.TownDataCacheManager;
import com.quackers29.businesscraft.menu.TradeMenu;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphScreen;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.util.ScreenNavigationHelper;
import com.quackers29.businesscraft.ui.util.UiTextWrap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * The trade screen: sell the input stack to a town, or buy from its stock, at the town's market
 * price. It owns the chrome, input routing and lifecycle; {@link TradeSellPanel} and
 * {@link TradeBuyPanel} draw the two halves from the server's {@link TradingViewModel}.
 */
public class BCModalInventoryScreen extends AbstractContainerScreen<TradeMenu> {
    private static final int PANEL_WIDTH = 320;
    private static final int PANEL_HEIGHT = 192;
    private static final int DIVIDER_X = 176;
    private static final int HEADER_HEIGHT = 22;

    private final Inventory inventory;
    private TradeSellPanel sellPanel;
    private TradeBuyPanel buyPanel;
    private TradeButton market;
    private TradeButton back;

    public BCModalInventoryScreen(TradeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.inventory = playerInventory;
        this.imageWidth = PANEL_WIDTH;
        this.imageHeight = PANEL_HEIGHT;
    }

    /** Screen factory for the server-opened trade menu. */
    public static BCModalInventoryScreen createTradeScreen(TradeMenu menu, Inventory playerInventory,
            Component title) {
        // The cached model may be another town's; the server sends this one's to a new menu
        TownDataCacheManager.clearTradingViewModel();
        return new BCModalInventoryScreen(menu, playerInventory, title);
    }

    @Override
    protected void init() {
        super.init();
        sellPanel = new TradeSellPanel(menu, font, leftPos, topPos);
        TradeBuyPanel previous = buyPanel;
        buyPanel = new TradeBuyPanel(menu, inventory, font, leftPos + DIVIDER_X + 6, topPos);
        buyPanel.restore(previous);
        back = new TradeButton(leftPos + imageWidth - UiTheme.BACK_SIZE - 2, topPos + 1,
                UiTheme.BACK_SIZE, UiTheme.BACK_SIZE);
        int marketWidth = Math.max(44, font.width("Market") + UiTheme.SPACE_3);
        market = new TradeButton(back.x() - marketWidth - UiTheme.SPACE_1, topPos + 1,
                marketWidth, UiTheme.BACK_SIZE);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTicks);
        TradingViewModel vm = TownDataCacheManager.getTradingViewModel();
        renderHeader(graphics, vm, mouseX, mouseY);
        sellPanel.render(graphics, vm, mouseX, mouseY);
        buyPanel.render(graphics, vm, mouseX, mouseY);
        renderTooltip(graphics, mouseX, mouseY);
        if (menu.getCarried().isEmpty()) {
            if (market.contains(mouseX, mouseY)) {
                graphics.renderTooltip(font, Component.literal("View global & town price history"), mouseX, mouseY);
            } else {
                sellPanel.renderTooltip(graphics, vm, mouseX, mouseY);
                buyPanel.renderTooltip(graphics, vm, mouseX, mouseY);
            }
        }
    }

    private void renderHeader(GuiGraphics graphics, TradingViewModel vm, int mouseX, int mouseY) {
        back.draw(graphics, font, "<", true, false, mouseX, mouseY);
        market.draw(graphics, font, "Market", menu.getTownBlockPos() != null, false, mouseX, mouseY);
        String budget = vm == null ? "" : vm.getBudget().text();
        int budgetX = market.x() - UiTheme.SPACE_2 - font.width(budget);
        graphics.drawString(font, budget, budgetX, topPos + 7,
                vm != null && vm.getBudget().exhausted() ? UiTheme.OFF_BG : UiTheme.MUTED, false);
        String name = vm == null ? title.getString() : vm.getDesk().townName();
        graphics.drawString(font,
                UiTextWrap.ellipsize(name, Math.max(0, budgetX - leftPos - UiTheme.SPACE_2 * 2), font::width),
                leftPos + UiTheme.SPACE_2, topPos + 7, UiTheme.GOLD, false);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, UiTheme.PANEL);
        graphics.renderOutline(leftPos, topPos, imageWidth, imageHeight, UiTheme.BORDER);
        graphics.fill(leftPos + 1, topPos + HEADER_HEIGHT, leftPos + imageWidth - 1, topPos + HEADER_HEIGHT + 1,
                UiTheme.LINE);
        graphics.fill(leftPos + DIVIDER_X, topPos + HEADER_HEIGHT, leftPos + DIVIDER_X + 1,
                topPos + imageHeight - 1, UiTheme.LINE);
        for (Slot slot : menu.slots) {
            graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17,
                    UiTheme.SECTION);
            graphics.renderOutline(leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18, UiTheme.LINE);
        }
        graphics.drawString(font, "Inventory", leftPos + TradeMenu.INVENTORY_X,
                topPos + TradeMenu.INVENTORY_Y - 12, UiTheme.MUTED, false);
    }

    /** The default title and inventory labels are replaced by the header and panels. */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (back.contains(mouseX, mouseY)) {
                playClickSound();
                onClose();
                return true;
            }
            if (market.contains(mouseX, mouseY) && menu.getTownBlockPos() != null && menu.getCarried().isEmpty()) {
                playClickSound();
                minecraft.setScreen(new MarketGraphScreen(this, menu.getTownBlockPos()));
                return true;
            }
            TradingViewModel vm = TownDataCacheManager.getTradingViewModel();
            if (sellPanel.click(vm, mouseX, mouseY) || buyPanel.click(vm, mouseX, mouseY, button)) {
                playClickSound();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return buyPanel.scroll(mouseX, mouseY, delta) || super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return buyPanel.drag(mouseX, mouseY, button, dragX, dragY)
                || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        buyPanel.release(mouseX, mouseY, button);
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void playClickSound() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    /** Selects the Nth offer (showcase harness). */
    public boolean showcaseSelectOffer(int row) {
        return buyPanel != null && buyPanel.selectRow(row);
    }

    /** Opens the Market Graph screen for this town (showcase harness). */
    public boolean showcaseOpenMarketGraph() {
        BlockPos townPos = menu.getTownBlockPos();
        if (townPos == null || minecraft == null) {
            return false;
        }
        minecraft.setScreen(new MarketGraphScreen(this, townPos));
        return true;
    }

    @Override
    public void onClose() {
        BlockPos townPos = menu.getTownBlockPos();
        if (minecraft.player == null) {
            super.onClose();
            return;
        }
        // Closes the server menu, which returns anything left in the trade slots.
        minecraft.player.closeContainer();
        if (townPos != null) {
            ScreenNavigationHelper.returnToTownInterface(minecraft, minecraft.player, townPos);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
