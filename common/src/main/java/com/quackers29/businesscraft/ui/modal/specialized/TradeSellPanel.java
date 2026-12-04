package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.menu.TradeMenu;
import com.quackers29.businesscraft.network.PlayerItemExchange;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.util.UiTextWrap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** The selling half of the trade screen: input slot, Sell button and payment slot. */
final class TradeSellPanel {
    private static final int TEXT_WIDTH = 160;

    private final TradeMenu menu;
    private final Font font;
    private final int left;
    private final int top;
    private final TradeButton sell;

    TradeSellPanel(TradeMenu menu, Font font, int left, int top) {
        this.menu = menu;
        this.font = font;
        this.left = left;
        this.top = top;
        this.sell = new TradeButton(left + 62, top + 38, 52, UiTheme.BUTTON_HEIGHT);
    }

    private TradeOffers.Preview preview(TradingViewModel vm) {
        ItemStack stack = menu.getInputSlot().getItem();
        if (stack.isEmpty()) {
            return TradeOffers.sale(vm, null, 0, true);
        }
        return TradeOffers.sale(vm, McIds.id(stack.getItem()).toString(), stack.getCount(),
                PlayerItemExchange.isPlainStackOf(stack, stack.getItem()));
    }

    void render(GuiGraphics graphics, TradingViewModel vm, int mouseX, int mouseY) {
        TradeOffers.Preview preview = preview(vm);
        graphics.drawString(font, "Sell to town", left + 8, top + 27, UiTheme.AQUA, false);
        sell.draw(graphics, font, "Sell", preview.allowed(), false, mouseX, mouseY);
        int headlineColor = TradeOffers.NOT_TRADED.equals(preview.headline()) ? UiTheme.OFF_BG
                : preview.allowed() ? UiTheme.TEXT : UiTheme.MUTED;
        line(graphics, preview.headline(), 62, headlineColor);
        line(graphics, preview.detail(), 73, UiTheme.MUTED);
        TradingViewModel.ItemQuote quote = quote(vm);
        if (quote != null) {
            line(graphics, TradeOffers.prices(quote), 84, UiTheme.TEXT);
        }
    }

    /** The market quote of the item in the input slot, or null if it is empty or not traded. */
    private TradingViewModel.ItemQuote quote(TradingViewModel vm) {
        ItemStack stack = menu.getInputSlot().getItem();
        return vm == null || stack.isEmpty() ? null : vm.getQuote(McIds.id(stack.getItem()).toString());
    }

    private void line(GuiGraphics graphics, String text, int y, int color) {
        graphics.drawString(font, UiTextWrap.ellipsize(text, TEXT_WIDTH, font::width), left + 8, top + y, color, false);
    }

    void renderTooltip(GuiGraphics graphics, TradingViewModel vm, int mouseX, int mouseY) {
        ItemStack stack = menu.getInputSlot().getItem();
        if (vm == null || stack.isEmpty() || !sell.contains(mouseX, mouseY)) {
            return;
        }
        TradeOffers.Preview preview = preview(vm);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("Sell " + stack.getCount() + " ").append(stack.getHoverName()));
        lines.add(Component.literal(preview.headline()));
        lines.add(Component.literal(preview.detail()));
        TradingViewModel.ItemQuote quote = quote(vm);
        if (quote != null) {
            lines.add(Component.literal("Global price: " + quote.globalDisplay() + " each"));
            lines.add(Component.literal("Town price: " + quote.townDisplay() + " each"));
            lines.add(Component.literal("The town pays "
                    + TradeOffers.percent(vm.getSpread().playerReceives()) + " of its price"));
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    /** True when the click was on the Sell button and a sale was sent. */
    boolean click(TradingViewModel vm, double mouseX, double mouseY) {
        return sell.contains(mouseX, mouseY) && preview(vm).allowed() && menu.processTrade();
    }
}
