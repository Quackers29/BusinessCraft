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
        line(graphics, preview.headline(), 64, preview.allowed() ? UiTheme.TEXT : UiTheme.MUTED);
        line(graphics, preview.detail(), 76, UiTheme.MUTED);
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
        graphics.renderComponentTooltip(font, List.of(
                Component.literal("Sell " + stack.getCount() + " ").append(stack.getHoverName()),
                Component.literal(preview.headline()),
                Component.literal(preview.detail())), mouseX, mouseY);
    }

    /** True when the click was on the Sell button and a sale was sent. */
    boolean click(TradingViewModel vm, double mouseX, double mouseY) {
        return sell.contains(mouseX, mouseY) && preview(vm).allowed() && menu.processTrade();
    }
}
