package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.menu.TradeMenu;
import com.quackers29.businesscraft.network.PlayerItemExchange;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import com.quackers29.businesscraft.ui.grid.UIGridBuilder;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.util.UiTextWrap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Objects;

/** The buying half of the trade screen: the town's offers, a quantity and the Buy button. */
final class TradeBuyPanel {
    private static final int[] QUANTITIES = { 1, 16, 64 };
    private static final int WIDTH = 132;
    private static final int GRID_TOP = 37;
    private static final int GRID_HEIGHT = 92;
    private static final int ROW_HEIGHT = 18;
    private static final int VISIBLE_ROWS = 5;

    private final TradeMenu menu;
    private final Inventory inventory;
    private final Font font;
    private final int left;
    private final int top;
    private final TradeButton[] quantityButtons = new TradeButton[QUANTITIES.length];
    private final TradeButton buy;
    private final UIGridBuilder grid;

    private List<TradingViewModel.BuyOffer> shown = List.of();
    private String selected;
    private int quantity = QUANTITIES[0];

    TradeBuyPanel(TradeMenu menu, Inventory inventory, Font font, int left, int top) {
        this.menu = menu;
        this.inventory = inventory;
        this.font = font;
        this.left = left;
        this.top = top;
        for (int i = 0; i < QUANTITIES.length; i++) {
            quantityButtons[i] = new TradeButton(left + i * 45, top + 133, 42, UiTheme.BUTTON_HEIGHT_COMPACT);
        }
        this.buy = new TradeButton(left, top + 165, WIDTH, UiTheme.BUTTON_HEIGHT);
        this.grid = UIGridBuilder.create(left, top + GRID_TOP, WIDTH, GRID_HEIGHT, 3)
                .drawBackground(false)
                .drawBorder(false)
                .withMargins(2, 1)
                .withSpacing(2, 0)
                .withRowHeight(ROW_HEIGHT)
                .withVerticalScroll(true, VISIBLE_ROWS);
    }

    private TradingViewModel.BuyOffer selectedOffer() {
        for (TradingViewModel.BuyOffer offer : shown) {
            if (offer.itemId().equals(selected)) {
                return offer;
            }
        }
        return null;
    }

    /** Rebuilds the rows when the offers or the selection change, keeping the scroll position. */
    private void refresh(TradingViewModel vm) {
        List<TradingViewModel.BuyOffer> offers = vm == null ? List.of() : vm.getDesk().offers();
        if (!offers.equals(shown)) {
            shown = offers;
            fillGrid();
        }
    }

    private void fillGrid() {
        grid.clearElements();
        for (int row = 0; row < shown.size(); row++) {
            TradingViewModel.BuyOffer offer = shown.get(row);
            grid.addItem(row, 0, item(offer.itemId()), offer.available(), null);
            boolean picked = Objects.equals(offer.itemId(), selected);
            grid.addLabel(row, 1, offer.quote().townDisplay(), picked ? UiTheme.GOLD : UiTheme.TEXT);
            grid.addLabel(row, 2, offer.quote().globalDisplay(), UiTheme.MUTED);
        }
        grid.updateTotalRows(shown.size());
    }

    private static Item item(String itemId) {
        return McIds.item(ResourceId.tryParse(itemId));
    }

    /** Currency items the player carries that the server would accept. */
    private int funds(TradingViewModel vm) {
        if (vm == null) {
            return 0;
        }
        Item currency = item(vm.getDesk().currencyItemId());
        int total = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (PlayerItemExchange.isPlainStackOf(stack, currency)) {
                total += stack.getCount();
            }
        }
        if (PlayerItemExchange.isPlainStackOf(menu.getCarried(), currency)) {
            total += menu.getCarried().getCount();
        }
        return total;
    }

    private TradeOffers.Preview preview(TradingViewModel vm) {
        return TradeOffers.purchase(vm, selectedOffer(), quantity, funds(vm));
    }

    void render(GuiGraphics graphics, TradingViewModel vm, int mouseX, int mouseY) {
        refresh(vm);
        graphics.drawString(font, "Buy", left, top + 27, UiTheme.AQUA, false);
        columnTitle(graphics, "Town", 1);
        columnTitle(graphics, "Global", 2);
        graphics.fill(left, top + GRID_TOP, left + WIDTH, top + GRID_TOP + GRID_HEIGHT, UiTheme.SECTION);
        if (shown.isEmpty()) {
            String empty = vm == null ? "Loading..." : "Nothing in stock";
            graphics.drawString(font, empty, left + (WIDTH - font.width(empty)) / 2, top + GRID_TOP + 40,
                    UiTheme.MUTED, false);
        } else {
            grid.render(graphics, mouseX, mouseY);
        }
        for (int i = 0; i < QUANTITIES.length; i++) {
            quantityButtons[i].draw(graphics, font, "x" + QUANTITIES[i], true, quantity == QUANTITIES[i],
                    mouseX, mouseY);
        }
        TradeOffers.Preview preview = preview(vm);
        line(graphics, preview.headline(), 154, preview.allowed() ? UiTheme.TEXT : UiTheme.MUTED);
        buy.draw(graphics, font, "Buy", preview.allowed(), false, mouseX, mouseY);
    }

    private void columnTitle(GuiGraphics graphics, String title, int column) {
        int centre = left + WIDTH * (2 * column + 1) / 6;
        graphics.drawString(font, title, centre - font.width(title) / 2, top + 27, UiTheme.MUTED, false);
    }

    private void line(GuiGraphics graphics, String text, int y, int color) {
        graphics.drawString(font, UiTextWrap.ellipsize(text, WIDTH, font::width), left, top + y, color, false);
    }

    void renderTooltip(GuiGraphics graphics, TradingViewModel vm, int mouseX, int mouseY) {
        if (vm == null) {
            return;
        }
        if (buy.contains(mouseX, mouseY)) {
            TradeOffers.Preview preview = preview(vm);
            graphics.renderComponentTooltip(font, List.of(Component.literal(preview.headline()),
                    Component.literal(preview.detail())), mouseX, mouseY);
            return;
        }
        int row = grid.getClickedRow(mouseX, mouseY);
        if (row >= 0 && row < shown.size()) {
            TradingViewModel.BuyOffer offer = shown.get(row);
            graphics.renderComponentTooltip(font, List.of(
                    Component.literal(offer.displayName()),
                    Component.literal("Global price: " + offer.quote().globalDisplay() + " each"),
                    Component.literal("Town price: " + offer.quote().townDisplay() + " each"),
                    Component.literal("You pay " + TradeOffers.percent(vm.getSpread().playerPays())
                            + " of the town price"),
                    Component.literal("In stock: " + offer.available())), mouseX, mouseY);
        }
    }

    /** True when the click selected something or sent a purchase. */
    boolean click(TradingViewModel vm, double mouseX, double mouseY, int button) {
        for (int i = 0; i < QUANTITIES.length; i++) {
            if (quantityButtons[i].contains(mouseX, mouseY)) {
                quantity = QUANTITIES[i];
                return true;
            }
        }
        if (buy.contains(mouseX, mouseY)) {
            TradingViewModel.BuyOffer offer = selectedOffer();
            if (offer == null || !preview(vm).allowed()) {
                return false;
            }
            menu.requestPurchase(offer.itemId(), quantity);
            return true;
        }
        int row = grid.getClickedRow((int) mouseX, (int) mouseY);
        if (row >= 0 && row < shown.size()) {
            selected = shown.get(row).itemId();
            fillGrid();
            return true;
        }
        return grid.mouseClicked((int) mouseX, (int) mouseY, button);
    }

    boolean scroll(double mouseX, double mouseY, double delta) {
        return grid.mouseScrolled((int) mouseX, (int) mouseY, delta);
    }

    boolean drag(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return grid.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    void release(double mouseX, double mouseY, int button) {
        grid.mouseReleased(mouseX, mouseY, button);
    }

    /** Keeps what the player picked across a window resize. */
    void restore(TradeBuyPanel previous) {
        if (previous != null) {
            selected = previous.selected;
            quantity = previous.quantity;
        }
    }

    /** Selects the Nth offer (showcase harness). */
    boolean selectRow(int row) {
        if (row < 0 || row >= shown.size()) {
            return false;
        }
        selected = shown.get(row).itemId();
        fillGrid();
        return true;
    }
}
