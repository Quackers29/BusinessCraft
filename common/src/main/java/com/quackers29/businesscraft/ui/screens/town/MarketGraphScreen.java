package com.quackers29.businesscraft.ui.screens.town;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.economy.GraphCategory;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.network.packets.ui.ClientMarketGraphCache;
import com.quackers29.businesscraft.network.packets.ui.MarketGraphCatalogPacket;
import com.quackers29.businesscraft.network.packets.ui.MarketGraphRequestPacket;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.ClippedSeries;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.HoverPoint;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.TimeRange;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.XAxis;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.YAxis;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.util.UiTextWrap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Market price history screen opened from the player trade window.
 * Displays a scrollable list of listed market items on the left and a dual-series
 * (Global vs. Town) line graph with selectable time ranges and hover inspection on the right.
 */
public class MarketGraphScreen extends Screen {

    private static final int HEADER_HEIGHT = 24;
    private static final int ROW_HEIGHT = 20;
    private static final int SCROLLBAR_WIDTH = UiTheme.SCROLLBAR + 1;
    private static final int RANGE_BUTTON_HEIGHT = UiTheme.BUTTON_HEIGHT_COMPACT;
    private static final int RANGE_BUTTON_GAP = 3;
    private static final float LINE_THICKNESS = 1.6f;
    private static final float OTHER_TOWN_LINE_THICKNESS = 1.2f;
    private static final int MAX_TOOLTIP_OTHER_TOWNS = 10;
    private static final String OTHER_TOWNS_LABEL = "Other Towns";
    private static final int TAB_HEIGHT = 14;

    private record RectButton(int x, int y, int width, int height) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    private record RenderedOtherTown(String townName, int color, ClippedSeries series) {
    }

    private final Screen parentScreen;
    private final BlockPos townPos;

    private final String backLabel;
    private GraphCategory selectedCategory;
    private TimeRange selectedRange = TimeRange.DAY_1;
    private boolean showOtherTowns;
    private String selectedResourceId;
    private boolean sessionOpened;
    private boolean sessionClosed;

    private int scrollOffset;
    private boolean draggingScrollbar;
    private int dragStartY;
    private int dragStartScroll;

    // Layout bounds recomputed on init / resize
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int dividerX;
    private int listX;
    private int listY;
    private int listW;
    private int listH;
    private int chartAreaX;
    private int chartAreaY;
    private int chartAreaW;
    private int chartAreaH;

    private RectButton backButton;
    private RectButton otherTownsButton;
    private final RectButton[] rangeButtons = new RectButton[TimeRange.values().length];
    private final RectButton[] categoryTabs = new RectButton[GraphCategory.values().length];
    private final Map<String, ItemStack> iconCache = new HashMap<>();

    /** Opens on Prices, from the Trade window. */
    public MarketGraphScreen(Screen parentScreen, BlockPos townPos) {
        this(parentScreen, townPos, GraphCategory.PRICES, "Back to Trade");
    }

    /** Opens on {@code initialCategory}; {@code backLabel} is the Back button's tooltip. */
    public MarketGraphScreen(Screen parentScreen, BlockPos townPos, GraphCategory initialCategory, String backLabel) {
        super(Component.literal("Graphs"));
        this.parentScreen = parentScreen;
        this.townPos = townPos;
        this.selectedCategory = initialCategory != null ? initialCategory : GraphCategory.STATS;
        this.backLabel = backLabel != null && !backLabel.isBlank() ? backLabel : "Back";
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();
        if (!sessionOpened && townPos != null) {
            sessionOpened = true;
            sessionClosed = false;
            PlatformAccess.getNetworkMessages().sendToServer(
                    MarketGraphRequestPacket.open(townPos, selectedCategory, selectedRange.windowTicks()));
        }
    }

    private void computeLayout() {
        int margin = Math.min(10, Math.max(4, Math.min(width, height) / 30));
        panelWidth = Math.min(720, Math.max(300, width - margin * 2));
        panelHeight = Math.min(420, Math.max(190, height - margin * 2));
        panelLeft = (width - panelWidth) / 2;
        panelTop = (height - panelHeight) / 2;

        backButton = new RectButton(
                panelLeft + panelWidth - UiTheme.BACK_SIZE - 2,
                panelTop + 2,
                UiTheme.BACK_SIZE,
                UiTheme.BACK_SIZE);

        TimeRange[] ranges = TimeRange.values();
        int rightEdge = backButton.x() - UiTheme.SPACE_2;
        int rangeY = panelTop + (HEADER_HEIGHT - RANGE_BUTTON_HEIGHT) / 2;
        for (int i = ranges.length - 1; i >= 0; i--) {
            int btnW = Math.max(24, font.width(ranges[i].label()) + 10);
            int btnX = rightEdge - btnW;
            rangeButtons[i] = new RectButton(btnX, rangeY, btnW, RANGE_BUTTON_HEIGHT);
            rightEdge = btnX - RANGE_BUTTON_GAP;
        }

        int otherW = Math.max(54, font.width(OTHER_TOWNS_LABEL) + 10);
        int otherX = rangeButtons[0].x() - UiTheme.SPACE_2 - otherW;
        otherTownsButton = new RectButton(otherX, rangeY, otherW, RANGE_BUTTON_HEIGHT);

        int bodyTop = panelTop + HEADER_HEIGHT + 1;
        int bodyH = panelHeight - HEADER_HEIGHT - 2;

        int selectorColW = Math.min(164, Math.max(114, panelWidth * 31 / 100));
        dividerX = panelLeft + selectorColW;

        listX = panelLeft + UiTheme.SPACE_1 + 2;
        listW = selectorColW - (UiTheme.SPACE_1 + 2) * 2;
        int tabsY = bodyTop + UiTheme.SPACE_1 + 2;
        GraphCategory[] categories = GraphCategory.values();
        int tabX = listX;
        for (int i = 0; i < categories.length; i++) {
            int tabRight = listX + (listW * (i + 1)) / categories.length;
            categoryTabs[i] = new RectButton(tabX, tabsY, tabRight - tabX - (i < categories.length - 1 ? 1 : 0), TAB_HEIGHT);
            tabX = tabRight;
        }
        listY = tabsY + TAB_HEIGHT + 2;
        listH = Math.max(40, bodyH - (UiTheme.SPACE_1 + 2) * 2 - TAB_HEIGHT - 2);

        chartAreaX = dividerX + UiTheme.SPACE_2;
        chartAreaY = bodyTop + UiTheme.SPACE_1 + 2;
        chartAreaW = Math.max(120, (panelLeft + panelWidth - UiTheme.SPACE_2) - chartAreaX);
        chartAreaH = Math.max(80, bodyH - (UiTheme.SPACE_1 + 2) * 2);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        renderBackground(graphics);
        graphics.fill(0, 0, width, height, UiTheme.OVERLAY);

        // Main panel chrome
        graphics.fill(panelLeft, panelTop, panelLeft + panelWidth, panelTop + panelHeight, UiTheme.PANEL);
        graphics.renderOutline(panelLeft, panelTop, panelWidth, panelHeight, UiTheme.BORDER);
        graphics.fill(panelLeft + 1, panelTop + HEADER_HEIGHT, panelLeft + panelWidth - 1,
                panelTop + HEADER_HEIGHT + 1, UiTheme.LINE);
        graphics.fill(dividerX, panelTop + HEADER_HEIGHT + 1, dividerX + 1,
                panelTop + panelHeight - 1, UiTheme.LINE);

        ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
        List<MarketGraphCatalogPacket.ItemSummary> allItems = cache.hasCatalogFor(townPos)
                ? cache.getItems()
                : List.of();
        ensureSelection(allItems);
        List<MarketGraphCatalogPacket.ItemSummary> items = itemsIn(allItems, selectedCategory);

        renderHeader(graphics, cache, mouseX, mouseY);
        renderCategoryTabs(graphics, allItems, mouseX, mouseY);
        renderItemList(graphics, items, mouseX, mouseY);

        MarketGraphCatalogPacket.ItemSummary selectedItem = findSelectedItem(items);
        List<Component> hoverTooltip = renderChartPanel(graphics, cache, selectedItem, mouseX, mouseY);

        super.render(graphics, mouseX, mouseY, partialTicks);

        if (hoverTooltip != null && !hoverTooltip.isEmpty()) {
            graphics.renderComponentTooltip(font, hoverTooltip, mouseX, mouseY);
        } else if (otherTownsButton.contains(mouseX, mouseY)) {
            boolean hasOthers = hasOtherTowns(cache);
            String tip = !hasOthers ? "No other towns"
                    : (showOtherTowns ? "Hide other towns" : "Show other towns");
            graphics.renderTooltip(font, Component.literal(tip), mouseX, mouseY);
        } else if (backButton.contains(mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.literal(backLabel), mouseX, mouseY);
        }
    }

    private void renderHeader(GuiGraphics graphics, ClientMarketGraphCache cache, int mouseX, int mouseY) {
        String townName = cache.hasCatalogFor(townPos) ? cache.getTownName() : "";
        String heading = townName.isEmpty() ? "Graphs" : "Graphs - " + townName;
        int leftLimit = otherTownsButton.x() - UiTheme.SPACE_2;
        int maxTitleW = Math.max(40, leftLimit - (panelLeft + UiTheme.SPACE_2));
        graphics.drawString(font, UiTextWrap.ellipsize(heading, maxTitleW, font::width),
                panelLeft + UiTheme.SPACE_2, panelTop + 8, UiTheme.GOLD, false);

        boolean hasOthers = hasOtherTowns(cache);
        boolean otherHovered = otherTownsButton.contains(mouseX, mouseY);
        int otherFill;
        int otherFrame;
        int otherFg;
        if (!hasOthers) {
            otherFill = UiTheme.BUTTON_DISABLED;
            otherFrame = UiTheme.LINE;
            otherFg = UiTheme.BUTTON_DISABLED_TEXT;
        } else if (showOtherTowns) {
            otherFill = otherHovered ? UiTheme.ON_BG_HOVER : UiTheme.ON_BG;
            otherFrame = UiTheme.BORDER;
            otherFg = UiTheme.ON_FG;
        } else {
            otherFill = otherHovered ? UiTheme.BUTTON_HOVER : UiTheme.BUTTON;
            otherFrame = UiTheme.LINE;
            otherFg = UiTheme.TEXT;
        }
        graphics.fill(otherTownsButton.x(), otherTownsButton.y(),
                otherTownsButton.x() + otherTownsButton.width(),
                otherTownsButton.y() + otherTownsButton.height(), otherFill);
        graphics.renderOutline(otherTownsButton.x(), otherTownsButton.y(),
                otherTownsButton.width(), otherTownsButton.height(), otherFrame);
        graphics.drawString(font, OTHER_TOWNS_LABEL,
                otherTownsButton.x() + (otherTownsButton.width() - font.width(OTHER_TOWNS_LABEL)) / 2,
                otherTownsButton.y() + (otherTownsButton.height() - 8) / 2, otherFg, false);

        TimeRange[] ranges = TimeRange.values();
        for (int i = 0; i < ranges.length; i++) {
            RectButton btn = rangeButtons[i];
            boolean active = ranges[i] == selectedRange;
            boolean hovered = btn.contains(mouseX, mouseY);
            int fill;
            int frame;
            int fg;
            if (active) {
                fill = hovered ? UiTheme.ON_BG_HOVER : UiTheme.ON_BG;
                frame = UiTheme.BORDER;
                fg = UiTheme.ON_FG;
            } else {
                fill = hovered ? UiTheme.BUTTON_HOVER : UiTheme.BUTTON;
                frame = UiTheme.LINE;
                fg = UiTheme.TEXT;
            }
            graphics.fill(btn.x(), btn.y(), btn.x() + btn.width(), btn.y() + btn.height(), fill);
            graphics.renderOutline(btn.x(), btn.y(), btn.width(), btn.height(), frame);
            String label = ranges[i].label();
            graphics.drawString(font, label,
                    btn.x() + (btn.width() - font.width(label)) / 2,
                    btn.y() + (btn.height() - 8) / 2, fg, false);
        }

        boolean backHovered = backButton.contains(mouseX, mouseY);
        graphics.fill(backButton.x(), backButton.y(),
                backButton.x() + backButton.width(), backButton.y() + backButton.height(),
                backHovered ? UiTheme.BUTTON_HOVER : UiTheme.BUTTON);
        graphics.renderOutline(backButton.x(), backButton.y(),
                backButton.width(), backButton.height(), UiTheme.LINE);
        graphics.drawString(font, "<",
                backButton.x() + (backButton.width() - font.width("<")) / 2,
                backButton.y() + (backButton.height() - 8) / 2, UiTheme.TEXT, false);
    }

    private void renderItemList(GuiGraphics graphics, List<MarketGraphCatalogPacket.ItemSummary> items,
            int mouseX, int mouseY) {
        graphics.fill(listX, listY, listX + listW, listY + listH, UiTheme.SECTION);
        graphics.renderOutline(listX, listY, listW, listH, UiTheme.LINE);

        if (items.isEmpty()) {
            String msg = ClientMarketGraphCache.getInstance().hasCatalogFor(townPos)
                    ? "Nothing to graph"
                    : "Loading...";
            graphics.drawString(font, msg,
                    listX + (listW - font.width(msg)) / 2,
                    listY + (listH - 8) / 2, UiTheme.MUTED, false);
            return;
        }

        int totalH = items.size() * ROW_HEIGHT;
        int innerX = listX + 1;
        int innerY = listY + 1;
        int innerH = Math.max(1, listH - 2);
        int maxScroll = Math.max(0, totalH - innerH);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        boolean showScrollbar = maxScroll > 0;
        int rowW = listW - 2 - (showScrollbar ? SCROLLBAR_WIDTH + 2 : 0);

        graphics.enableScissor(innerX, innerY, innerX + rowW, innerY + innerH);
        for (int i = 0; i < items.size(); i++) {
            int rowTop = innerY + i * ROW_HEIGHT - scrollOffset;
            if (rowTop + ROW_HEIGHT <= innerY || rowTop >= innerY + innerH) {
                continue;
            }
            MarketGraphCatalogPacket.ItemSummary item = items.get(i);
            boolean selected = Objects.equals(item.resourceId(), selectedResourceId);
            boolean hovered = mouseX >= innerX && mouseX < innerX + rowW
                    && mouseY >= Math.max(innerY, rowTop)
                    && mouseY < Math.min(innerY + innerH, rowTop + ROW_HEIGHT);

            int bg = selected ? UiTheme.ROW_SELECTED
                    : hovered ? UiTheme.ROW_HOVER
                    : (i % 2 == 0 ? UiTheme.ROW : UiTheme.ROW_ALT);
            graphics.fill(innerX, rowTop, innerX + rowW, rowTop + ROW_HEIGHT, bg);
            if (selected) {
                graphics.fill(innerX, rowTop, innerX + 2, rowTop + ROW_HEIGHT, UiTheme.BORDER);
            }

            ItemStack icon = resolveIcon(item.itemId());
            if (!icon.isEmpty()) {
                graphics.renderItem(icon, innerX + 4, rowTop + 2);
            }

            boolean rowGlobal = item.hasGlobal();
            String priceText = rowGlobal
                    ? MarketGraphMath.formatPrice(item.currentGlobalPrice())
                    : MarketGraphMath.formatValue(item.currentTownPrice(), item.allowZero());
            int priceW = font.width(priceText);
            int priceX = innerX + rowW - priceW - 4;
            int nameX = innerX + 23;
            int maxNameW = Math.max(12, priceX - nameX - 4);
            String nameText = UiTextWrap.ellipsize(item.displayName(), maxNameW, font::width);

            graphics.drawString(font, nameText, nameX, rowTop + 6,
                    selected ? UiTheme.GOLD : UiTheme.TEXT, false);
            graphics.drawString(font, priceText, priceX, rowTop + 6,
                    selected ? (rowGlobal ? UiTheme.GRAPH_GLOBAL : UiTheme.GRAPH_TOWN) : UiTheme.MUTED, false);
        }
        graphics.disableScissor();

        if (showScrollbar) {
            int trackX = listX + listW - SCROLLBAR_WIDTH - 2;
            int trackY = innerY + 1;
            int trackH = Math.max(10, innerH - 2);
            graphics.fill(trackX, trackY, trackX + SCROLLBAR_WIDTH, trackY + trackH, UiTheme.TRACK);

            int thumbH = Math.max(14, (int) ((long) trackH * innerH / totalH));
            int thumbTravel = Math.max(1, trackH - thumbH);
            int thumbY = trackY + (int) ((long) scrollOffset * thumbTravel / maxScroll);
            graphics.fill(trackX, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + thumbH, UiTheme.BORDER);
        }
    }

    private List<Component> renderChartPanel(GuiGraphics graphics, ClientMarketGraphCache cache,
            MarketGraphCatalogPacket.ItemSummary selectedItem, int mouseX, int mouseY) {
        if (selectedItem == null) {
            String msg = cache.hasCatalogFor(townPos) ? "Select a graph" : "Loading history...";
            graphics.drawString(font, msg,
                    chartAreaX + (chartAreaW - font.width(msg)) / 2,
                    chartAreaY + (chartAreaH - 8) / 2, UiTheme.MUTED, false);
            return null;
        }

        boolean hasGlobal = selectedItem.hasGlobal();
        boolean allowZero = selectedItem.allowZero();
        ClientMarketGraphCache.SeriesData series = cache.getSeries(selectedItem.resourceId());
        long nowTick = cache.getCurrentGameTick();
        long[] rawGlobalTicks = series != null ? series.globalTicks() : new long[0];
        float[] rawGlobalPrices = series != null ? series.globalPrices() : new float[0];
        long[] rawTownTicks = series != null ? series.townTicks() : new long[0];
        float[] rawTownPrices = series != null ? series.townPrices() : new float[0];
        List<ClientMarketGraphCache.OtherTownSnapshot> rawOthers = series != null ? series.otherTowns() : List.of();

        // Anchor latest tick at the newest sample or current server tick
        long latestSampleTick = nowTick;
        if (rawGlobalTicks.length > 0) {
            latestSampleTick = Math.max(latestSampleTick, rawGlobalTicks[rawGlobalTicks.length - 1]);
        }
        if (rawTownTicks.length > 0) {
            latestSampleTick = Math.max(latestSampleTick, rawTownTicks[rawTownTicks.length - 1]);
        }
        if (showOtherTowns) {
            for (ClientMarketGraphCache.OtherTownSnapshot other : rawOthers) {
                long[] ot = other.ticks();
                if (ot.length > 0) {
                    latestSampleTick = Math.max(latestSampleTick, ot[ot.length - 1]);
                }
            }
        }

        ClippedSeries global = !hasGlobal
                ? ClippedSeries.EMPTY
                : MarketGraphMath.clipWindow(rawGlobalTicks, rawGlobalPrices, latestSampleTick, selectedRange);
        ClippedSeries town = MarketGraphMath.clipWindow(
                rawTownTicks, rawTownPrices, latestSampleTick, selectedRange, allowZero);
        List<RenderedOtherTown> visibleOthers = new ArrayList<>();
        if (showOtherTowns && !rawOthers.isEmpty()) {
            for (int i = 0; i < rawOthers.size(); i++) {
                ClientMarketGraphCache.OtherTownSnapshot other = rawOthers.get(i);
                ClippedSeries clipped = MarketGraphMath.clipWindow(
                        other.ticks(), other.prices(), latestSampleTick, selectedRange, allowZero);
                int color = UiTheme.graphOtherTownColor(i);
                String name = other.townName().isEmpty() ? "Town" : other.townName();
                visibleOthers.add(new RenderedOtherTown(name, color, clipped));
            }
        }

        float currentGlobal = series != null && series.currentGlobalPrice() > 0.0f
                ? series.currentGlobalPrice() : selectedItem.currentGlobalPrice();
        float currentTown = series != null && (allowZero ? series.currentTownPrice() >= 0.0f : series.currentTownPrice() > 0.0f)
                ? series.currentTownPrice() : selectedItem.currentTownPrice();

        // --- Item Header (Line 1: icon + item name + range % change) ---
        int headerY = chartAreaY;
        ItemStack icon = resolveIcon(selectedItem.itemId());
        int titleX = chartAreaX;
        if (!icon.isEmpty()) {
            graphics.renderItem(icon, chartAreaX, headerY - 1);
            titleX += 20;
        }

        float pct = MarketGraphMath.percentChange(!global.isEmpty() ? global : town);
        String pctText = Float.isFinite(pct)
                ? MarketGraphMath.formatPercentChange(pct) + " (" + selectedRange.label() + ")"
                : "";
        int pctW = font.width(pctText);
        int pctX = chartAreaX + chartAreaW - pctW;
        if (!pctText.isEmpty()) {
            int pctColor = pct > 0.05f ? UiTheme.ON_BG : (pct < -0.05f ? UiTheme.OFF_BG : UiTheme.MUTED);
            graphics.drawString(font, pctText, pctX, headerY + 3, pctColor, false);
        }
        int maxItemNameW = Math.max(30, (pctText.isEmpty() ? chartAreaX + chartAreaW : pctX - UiTheme.SPACE_2) - titleX);
        graphics.drawString(font, UiTextWrap.ellipsize(selectedItem.displayName(), maxItemNameW, font::width),
                titleX, headerY + 3, UiTheme.TEXT, false);

        // --- Item Header (Line 2: Legend + live Global & Town prices / Town Treasury balance) ---
        int legendY = headerY + 18;
        String townPrefix = currentTownLabel(cache) + ": ";
        String townLabel = townPrefix + formatMetric(currentTown, selectedItem, cache);
        int curX = chartAreaX;
        if (hasGlobal) {
            String globalLabel = "Global: " + formatMetric(currentGlobal, selectedItem, cache);
            int neededLegendW = 9 + font.width(globalLabel) + 12 + 9 + font.width(townLabel);
            if (neededLegendW > chartAreaW) {
                globalLabel = "Global: " + MarketGraphMath.formatPrice(currentGlobal);
                townLabel = townPrefix + MarketGraphMath.formatPrice(currentTown);
            }
            graphics.fill(curX, legendY + 1, curX + 6, legendY + 7, UiTheme.GRAPH_GLOBAL);
            curX += 9;
            graphics.drawString(font, globalLabel, curX, legendY, UiTheme.GRAPH_GLOBAL, false);
            curX += font.width(globalLabel) + 12;
        }

        graphics.fill(curX, legendY + 1, curX + 6, legendY + 7, UiTheme.GRAPH_TOWN);
        curX += 9;
        int remainW = Math.max(20, chartAreaX + chartAreaW - curX);
        graphics.drawString(font, UiTextWrap.ellipsize(townLabel, remainW, font::width),
                curX, legendY, UiTheme.GRAPH_TOWN, false);

        int plotY = legendY + 17;
        if (!visibleOthers.isEmpty()) {
            int otherLegendY = legendY + 12;
            renderOtherTownLegend(graphics, visibleOthers, chartAreaX, otherLegendY, chartAreaW);
            plotY = otherLegendY + 13;
        }

        // --- Compute Y-axis & Plot Box ---
        float dataMin = Float.POSITIVE_INFINITY;
        float dataMax = Float.NEGATIVE_INFINITY;
        for (float p : global.prices()) {
            if (p < dataMin) dataMin = p;
            if (p > dataMax) dataMax = p;
        }
        for (float p : town.prices()) {
            if (p < dataMin) dataMin = p;
            if (p > dataMax) dataMax = p;
        }
        boolean hasOtherData = false;
        for (RenderedOtherTown other : visibleOthers) {
            if (!other.series().isEmpty()) {
                hasOtherData = true;
                for (float p : other.series().prices()) {
                    if (p < dataMin) dataMin = p;
                    if (p > dataMax) dataMax = p;
                }
            }
        }
        boolean hasData = !global.isEmpty() || !town.isEmpty() || hasOtherData;
        if (!hasData) {
            // Sensible placeholder axis around live prices so the empty frame looks balanced
            float fallback = hasGlobal && currentGlobal > 0.0f ? currentGlobal
                    : (currentTown > 0.0f ? currentTown : 1.0f);
            dataMin = fallback;
            dataMax = fallback;
        }

        YAxis yAxis = MarketGraphMath.computeYAxis(dataMin, dataMax, 4);
        int maxYLabelW = 24;
        for (String lbl : yAxis.labels()) {
            maxYLabelW = Math.max(maxYLabelW, font.width(lbl));
        }

        int xAxisH = 14;
        int plotH = Math.max(54, chartAreaY + chartAreaH - plotY - xAxisH);
        int yAxisW = maxYLabelW + 6;
        int plotX = chartAreaX + yAxisW;
        int plotW = Math.max(80, chartAreaX + chartAreaW - plotX - 2);

        // Plot canvas & frame
        graphics.fill(plotX, plotY, plotX + plotW, plotY + plotH, UiTheme.GRAPH_BG);
        graphics.renderOutline(plotX, plotY, plotW, plotH, UiTheme.LINE);

        // Y-axis gridlines & labels
        for (int i = 0; i < yAxis.ticks().length; i++) {
            int gy = Math.round(MarketGraphMath.yForPrice(yAxis.ticks()[i], yAxis.min(), yAxis.max(), plotY + 2, plotH - 4));
            if (gy > plotY && gy < plotY + plotH - 1) {
                graphics.fill(plotX + 1, gy, plotX + plotW - 1, gy + 1, UiTheme.GRAPH_GRID);
            }
            String lbl = yAxis.labels()[i];
            int ly = Math.max(plotY - 2, Math.min(plotY + plotH - 7, gy - 4));
            graphics.drawString(font, lbl, plotX - 4 - font.width(lbl), ly, UiTheme.MUTED, false);
        }

        if (!hasData) {
            String emptyMsg = series == null ? "Loading history..." : "No history yet";
            graphics.drawString(font, emptyMsg,
                    plotX + (plotW - font.width(emptyMsg)) / 2,
                    plotY + (plotH - 8) / 2, UiTheme.MUTED, false);
            return null;
        }

        // X-axis bounds
        long minDataTick = Long.MAX_VALUE;
        long maxDataTick = Long.MIN_VALUE;
        if (!global.isEmpty()) {
            minDataTick = Math.min(minDataTick, global.ticks()[0]);
            maxDataTick = Math.max(maxDataTick, global.ticks()[global.size() - 1]);
        }
        if (!town.isEmpty()) {
            minDataTick = Math.min(minDataTick, town.ticks()[0]);
            maxDataTick = Math.max(maxDataTick, town.ticks()[town.size() - 1]);
        }
        for (RenderedOtherTown other : visibleOthers) {
            if (!other.series().isEmpty()) {
                minDataTick = Math.min(minDataTick, other.series().ticks()[0]);
                maxDataTick = Math.max(maxDataTick, other.series().ticks()[other.series().size() - 1]);
            }
        }
        long xMax = Math.max(maxDataTick, latestSampleTick);
        long xMin = selectedRange == TimeRange.ALL
                ? minDataTick
                : Math.min(minDataTick, xMax - selectedRange.windowTicks());
        if (selectedRange != TimeRange.ALL) {
            xMin = xMax - selectedRange.windowTicks();
        }
        int xLabelCount = plotW >= 260 ? 5 : 4;
        XAxis xAxis = MarketGraphMath.computeXAxis(xMin, xMax, xMax, xLabelCount);

        // X-axis vertical subtle gridlines & labels
        int lastLabelRight = Integer.MIN_VALUE;
        for (int i = 0; i < xAxis.ticks().length; i++) {
            int gx = Math.round(MarketGraphMath.xForTick(xAxis.ticks()[i], xAxis.minTick(), xAxis.maxTick(), plotX + 2, plotW - 4));
            if (i > 0 && i < xAxis.ticks().length - 1 && gx > plotX + 2 && gx < plotX + plotW - 2) {
                graphics.fill(gx, plotY + 1, gx + 1, plotY + plotH - 1, UiTheme.GRAPH_GRID);
            }
            graphics.fill(gx, plotY + plotH, gx + 1, plotY + plotH + 3, UiTheme.LINE);
            String lbl = xAxis.labels()[i];
            int lw = font.width(lbl);
            int lx;
            if (i == 0) {
                lx = plotX;
            } else if (i == xAxis.ticks().length - 1) {
                lx = plotX + plotW - lw;
            } else {
                lx = gx - lw / 2;
            }
            if (lx > lastLabelRight + 4) {
                graphics.drawString(font, lbl, lx, plotY + plotH + 5, UiTheme.MUTED, false);
                lastLabelRight = lx + lw;
            }
        }

        // Draw series polylines inside scissored plot interior (other towns behind Global & current Town)
        int innerPlotX = plotX + 2;
        int innerPlotY = plotY + 2;
        int innerPlotW = Math.max(1, plotW - 4);
        int innerPlotH = Math.max(1, plotH - 4);

        graphics.enableScissor(plotX + 1, plotY + 1, plotX + plotW - 1, plotY + plotH - 1);
        for (RenderedOtherTown other : visibleOthers) {
            drawSeries(graphics, other.series(), xAxis.minTick(), xAxis.maxTick(), yAxis.min(), yAxis.max(),
                    innerPlotX, innerPlotY, innerPlotW, innerPlotH, other.color(), OTHER_TOWN_LINE_THICKNESS);
        }
        drawSeries(graphics, global, xAxis.minTick(), xAxis.maxTick(), yAxis.min(), yAxis.max(),
                innerPlotX, innerPlotY, innerPlotW, innerPlotH, UiTheme.GRAPH_GLOBAL, LINE_THICKNESS);
        drawSeries(graphics, town, xAxis.minTick(), xAxis.maxTick(), yAxis.min(), yAxis.max(),
                innerPlotX, innerPlotY, innerPlotW, innerPlotH, UiTheme.GRAPH_TOWN, LINE_THICKNESS);
        graphics.disableScissor();

        int maxSeriesSize = Math.max(global.size(), town.size());
        for (RenderedOtherTown other : visibleOthers) {
            maxSeriesSize = Math.max(maxSeriesSize, other.series().size());
        }
        if (maxSeriesSize <= 1) {
            String hint = "1 sample recorded";
            graphics.drawString(font, hint, plotX + 5, plotY + plotH - 12, UiTheme.MUTED, false);
        }

        // Hover vertical guide + markers + tooltip
        if (mouseX >= plotX && mouseX <= plotX + plotW && mouseY >= plotY && mouseY <= plotY + plotH) {
            List<ClippedSeries> extraSeries = visibleOthers.isEmpty()
                    ? List.of()
                    : visibleOthers.stream().map(RenderedOtherTown::series).toList();
            HoverPoint hover = MarketGraphMath.hoverAt(mouseX, innerPlotX, innerPlotW,
                    xAxis.minTick(), xAxis.maxTick(), global, town, extraSeries);
            if (hover != null) {
                int gx = Math.max(plotX + 1, Math.min(plotX + plotW - 2, hover.guideX()));
                graphics.fill(gx, plotY + 1, gx + 1, plotY + plotH - 1, UiTheme.GRAPH_GUIDE);

                for (RenderedOtherTown other : visibleOthers) {
                    float otherPrice = MarketGraphMath.priceNearTick(other.series(), hover.tick());
                    if (Float.isFinite(otherPrice)) {
                        int oy = Math.round(MarketGraphMath.yForPrice(
                                otherPrice, yAxis.min(), yAxis.max(), innerPlotY, innerPlotH));
                        drawMarker(graphics, gx, oy, other.color());
                    }
                }
                if (hover.hasGlobal()) {
                    int gy = Math.round(MarketGraphMath.yForPrice(
                            hover.globalPrice(), yAxis.min(), yAxis.max(), innerPlotY, innerPlotH));
                    drawMarker(graphics, gx, gy, UiTheme.GRAPH_GLOBAL);
                }
                if (hover.hasTown()) {
                    int ty = Math.round(MarketGraphMath.yForPrice(
                            hover.townPrice(), yAxis.min(), yAxis.max(), innerPlotY, innerPlotH));
                    drawMarker(graphics, gx, ty, UiTheme.GRAPH_TOWN);
                }

                List<Component> tip = new ArrayList<>(3 + Math.min(visibleOthers.size(), MAX_TOOLTIP_OTHER_TOWNS));
                tip.add(Component.literal("Time: " + MarketGraphMath.formatRelativeTime(hover.tick(), xMax)));
                if (hover.hasGlobal()) {
                    tip.add(Component.literal("Global: " + formatMetric(hover.globalPrice(), selectedItem, cache))
                            .withStyle(s -> s.withColor(UiTheme.GRAPH_GLOBAL & 0xFFFFFF)));
                }
                if (hover.hasTown()) {
                    tip.add(Component.literal(townPrefix + formatMetric(hover.townPrice(), selectedItem, cache))
                            .withStyle(s -> s.withColor(UiTheme.GRAPH_TOWN & 0xFFFFFF)));
                }
                int shownOthers = 0;
                int hiddenOthers = 0;
                for (RenderedOtherTown other : visibleOthers) {
                    float otherPrice = MarketGraphMath.priceNearTick(other.series(), hover.tick());
                    if (!Float.isFinite(otherPrice)) {
                        continue;
                    }
                    if (shownOthers < MAX_TOOLTIP_OTHER_TOWNS) {
                        int rgb = other.color() & 0xFFFFFF;
                        tip.add(Component.literal(other.townName() + ": "
                                        + formatMetric(otherPrice, selectedItem, cache))
                                .withStyle(s -> s.withColor(rgb)));
                        shownOthers++;
                    } else {
                        hiddenOthers++;
                    }
                }
                if (hiddenOthers > 0) {
                    tip.add(Component.literal("+" + hiddenOthers + " more town" + (hiddenOthers == 1 ? "" : "s"))
                            .withStyle(s -> s.withColor(UiTheme.MUTED & 0xFFFFFF)));
                }
                return tip;
            }
        }
        return null;
    }

    private static String currentTownLabel(ClientMarketGraphCache cache) {
        String name = cache.getTownName();
        return (name != null && !name.isBlank()) ? "\u2605 " + name : "\u2605 Town";
    }

    /** A value with its metric's unit: currency names are pluralised, other units via {@link MarketGraphMath#formatWithUnit}. */
    private static String formatMetric(float value, MarketGraphCatalogPacket.ItemSummary item,
            ClientMarketGraphCache cache) {
        String unit = item.unitLabel();
        String currency = cache.getCurrencyName();
        if (!unit.isEmpty() && currency != null && unit.equals(currency)) {
            String number = MarketGraphMath.formatValue(value, item.allowZero());
            return "-".equals(number) ? number : number + currencyUnit(value, currency);
        }
        return MarketGraphMath.formatWithUnit(value, item.allowZero(), unit);
    }

    private static List<MarketGraphCatalogPacket.ItemSummary> itemsIn(
            List<MarketGraphCatalogPacket.ItemSummary> items, GraphCategory category) {
        List<MarketGraphCatalogPacket.ItemSummary> out = new ArrayList<>();
        for (MarketGraphCatalogPacket.ItemSummary item : items) {
            if (item.category() == category) {
                out.add(item);
            }
        }
        return out;
    }

    private void renderCategoryTabs(GuiGraphics graphics, List<MarketGraphCatalogPacket.ItemSummary> allItems,
            int mouseX, int mouseY) {
        GraphCategory[] categories = GraphCategory.values();
        for (int i = 0; i < categories.length; i++) {
            RectButton tab = categoryTabs[i];
            boolean available = !itemsIn(allItems, categories[i]).isEmpty();
            boolean active = categories[i] == selectedCategory;
            boolean hovered = available && tab.contains(mouseX, mouseY);
            int fill;
            int frame;
            int fg;
            if (!available) {
                fill = UiTheme.BUTTON_DISABLED;
                frame = UiTheme.LINE;
                fg = UiTheme.BUTTON_DISABLED_TEXT;
            } else if (active) {
                fill = hovered ? UiTheme.ON_BG_HOVER : UiTheme.ON_BG;
                frame = UiTheme.BORDER;
                fg = UiTheme.ON_FG;
            } else {
                fill = hovered ? UiTheme.BUTTON_HOVER : UiTheme.BUTTON;
                frame = UiTheme.LINE;
                fg = UiTheme.TEXT;
            }
            graphics.fill(tab.x(), tab.y(), tab.x() + tab.width(), tab.y() + tab.height(), fill);
            graphics.renderOutline(tab.x(), tab.y(), tab.width(), tab.height(), frame);
            String label = UiTextWrap.ellipsize(categories[i].label(), Math.max(8, tab.width() - 4), font::width);
            graphics.drawString(font, label, tab.x() + (tab.width() - font.width(label)) / 2,
                    tab.y() + (tab.height() - 8) / 2, fg, false);
        }
    }

    private void selectCategory(GraphCategory category) {
        ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
        List<MarketGraphCatalogPacket.ItemSummary> inCategory = cache.hasCatalogFor(townPos)
                ? itemsIn(cache.getItems(), category) : List.of();
        if (category == selectedCategory || inCategory.isEmpty()) {
            return;
        }
        selectedCategory = category;
        scrollOffset = 0;
        selectResource(inCategory.get(0).resourceId());
    }

    private void selectRange(TimeRange range) {
        if (range == null || range == selectedRange) {
            return;
        }
        selectedRange = range;
        // The server sends only the visible window, so a new range needs a fresh series
        if (townPos != null && selectedResourceId != null) {
            PlatformAccess.getNetworkMessages().sendToServer(
                    MarketGraphRequestPacket.select(townPos, selectedResourceId, range.windowTicks()));
        }
    }

    private void renderOtherTownLegend(GuiGraphics graphics, List<RenderedOtherTown> others,
            int x, int y, int maxWidth) {
        int curX = x;
        int limitX = x + maxWidth;
        int total = others.size();
        for (int i = 0; i < total; i++) {
            RenderedOtherTown other = others.get(i);
            int remaining = total - i - 1;
            String overflowLabel = remaining > 0 ? "+" + remaining + " more" : "";
            int overflowReserve = remaining > 0 ? font.width(overflowLabel) + 8 : 0;

            String name = UiTextWrap.ellipsize(other.townName(), 96, font::width);
            int itemW = 8 + font.width(name);
            if (i > 0 && curX + itemW + overflowReserve > limitX) {
                String more = "+" + (total - i) + " more";
                graphics.drawString(font, more, curX, y, UiTheme.MUTED, false);
                return;
            }
            int drawMaxW = Math.max(16, limitX - curX - 8 - overflowReserve);
            String fitted = UiTextWrap.ellipsize(name, drawMaxW, font::width);
            graphics.fill(curX, y + 1, curX + 5, y + 6, other.color());
            graphics.drawString(font, fitted, curX + 7, y, other.color(), false);
            curX += 7 + font.width(fitted) + 8;
        }
    }

    private boolean hasOtherTowns(ClientMarketGraphCache cache) {
        if (selectedResourceId == null || !cache.hasCatalogFor(townPos)) {
            return false;
        }
        ClientMarketGraphCache.SeriesData data = cache.getSeries(selectedResourceId);
        return data != null && !data.otherTowns().isEmpty();
    }

    private static void drawSeries(GuiGraphics graphics, ClippedSeries series,
            long xMin, long xMax, float yMin, float yMax,
            int plotX, int plotY, int plotW, int plotH, int color, float thickness) {
        int n = series.size();
        if (n == 0) {
            return;
        }
        if (n == 1) {
            int px = Math.round(MarketGraphMath.xForTick(series.ticks()[0], xMin, xMax, plotX, plotW));
            int py = Math.round(MarketGraphMath.yForPrice(series.prices()[0], yMin, yMax, plotY, plotH));
            drawMarker(graphics, px, py, color);
            return;
        }

        Matrix4f matrix = graphics.pose().last().pose();
        VertexConsumer consumer = graphics.bufferSource().getBuffer(RenderType.gui());
        int a = (color >>> 24) & 0xFF;
        int r = (color >>> 16) & 0xFF;
        int g = (color >>> 8) & 0xFF;
        int b = color & 0xFF;
        float half = thickness * 0.5f;

        float prevX = MarketGraphMath.xForTick(series.ticks()[0], xMin, xMax, plotX, plotW);
        float prevY = MarketGraphMath.yForPrice(series.prices()[0], yMin, yMax, plotY, plotH);
        for (int i = 1; i < n; i++) {
            float curX = MarketGraphMath.xForTick(series.ticks()[i], xMin, xMax, plotX, plotW);
            float curY = MarketGraphMath.yForPrice(series.prices()[i], yMin, yMax, plotY, plotH);
            emitSegmentQuad(consumer, matrix, prevX, prevY, curX, curY, half, r, g, b, a);
            prevX = curX;
            prevY = curY;
        }
        graphics.flush();

        // Draw subtle data points when the series is sparse
        if (n <= 20) {
            for (int i = 0; i < n; i++) {
                int px = Math.round(MarketGraphMath.xForTick(series.ticks()[i], xMin, xMax, plotX, plotW));
                int py = Math.round(MarketGraphMath.yForPrice(series.prices()[i], yMin, yMax, plotY, plotH));
                graphics.fill(px - 1, py - 1, px + 2, py + 2, color);
            }
        }
    }

    private static void emitSegmentQuad(VertexConsumer consumer, Matrix4f matrix,
            float x1, float y1, float x2, float y2, float halfWidth,
            int r, int g, int b, int a) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1e-4f) {
            return;
        }
        float nx = (-dy / len) * halfWidth;
        float ny = (dx / len) * halfWidth;

        // Counter-clockwise winding in screen space (Y-down), matching GuiGraphics.fill
        consumer.vertex(matrix, x1 - nx, y1 - ny, 0.0f).color(r, g, b, a).endVertex();
        consumer.vertex(matrix, x1 + nx, y1 + ny, 0.0f).color(r, g, b, a).endVertex();
        consumer.vertex(matrix, x2 + nx, y2 + ny, 0.0f).color(r, g, b, a).endVertex();
        consumer.vertex(matrix, x2 - nx, y2 - ny, 0.0f).color(r, g, b, a).endVertex();
    }

    private static void drawMarker(GuiGraphics graphics, int cx, int cy, int color) {
        graphics.fill(cx - 3, cy - 3, cx + 4, cy + 4, UiTheme.GRAPH_BG);
        graphics.fill(cx - 2, cy - 2, cx + 3, cy + 3, color);
    }

    private static String currencyUnit(float price, String currencyName) {
        if (currencyName == null || currencyName.isBlank()) {
            return "";
        }
        if (Math.abs(price - 1.0f) > 1e-4f && !currencyName.endsWith("s") && !currencyName.endsWith("S")) {
            return " " + currencyName + "s";
        }
        return " " + currencyName;
    }

    private void ensureSelection(List<MarketGraphCatalogPacket.ItemSummary> items) {
        if (items.isEmpty()) {
            return;
        }
        if (selectedResourceId != null) {
            for (MarketGraphCatalogPacket.ItemSummary item : items) {
                if (item.resourceId().equals(selectedResourceId)) {
                    selectedCategory = item.category();
                    return;
                }
            }
        }
        // The server pushes the opening tab's first metric on OPEN, or the first metric overall
        List<MarketGraphCatalogPacket.ItemSummary> inCategory = itemsIn(items, selectedCategory);
        MarketGraphCatalogPacket.ItemSummary first = inCategory.isEmpty() ? items.get(0) : inCategory.get(0);
        selectedCategory = first.category();
        selectedResourceId = first.resourceId();
    }

    private MarketGraphCatalogPacket.ItemSummary findSelectedItem(List<MarketGraphCatalogPacket.ItemSummary> items) {
        if (selectedResourceId == null) {
            return null;
        }
        for (MarketGraphCatalogPacket.ItemSummary item : items) {
            if (item.resourceId().equals(selectedResourceId)) {
                return item;
            }
        }
        return null;
    }

    private void selectResource(String resourceId) {
        if (resourceId == null || resourceId.equals(selectedResourceId)) {
            return;
        }
        selectedResourceId = resourceId;
        if (townPos != null) {
            PlatformAccess.getNetworkMessages().sendToServer(
                    MarketGraphRequestPacket.select(townPos, resourceId, selectedRange.windowTicks()));
        }
    }

    private ItemStack resolveIcon(String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return iconCache.computeIfAbsent(itemId, id -> {
            ResourceId rid = ResourceId.tryParse(id);
            if (rid == null || !McIds.exists(rid)) {
                return ItemStack.EMPTY;
            }
            Item item = McIds.item(rid);
            return item == null ? ItemStack.EMPTY : new ItemStack(item);
        });
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (backButton.contains(mouseX, mouseY)) {
            playClickSound();
            onClose();
            return true;
        }
        if (otherTownsButton.contains(mouseX, mouseY)) {
            if (hasOtherTowns(ClientMarketGraphCache.getInstance())) {
                showOtherTowns = !showOtherTowns;
                playClickSound();
            }
            return true;
        }
        TimeRange[] ranges = TimeRange.values();
        for (int i = 0; i < ranges.length; i++) {
            if (rangeButtons[i].contains(mouseX, mouseY)) {
                if (selectedRange != ranges[i]) {
                    selectRange(ranges[i]);
                    playClickSound();
                }
                return true;
            }
        }
        GraphCategory[] categories = GraphCategory.values();
        for (int i = 0; i < categories.length; i++) {
            if (categoryTabs[i].contains(mouseX, mouseY)) {
                if (categories[i] != selectedCategory) {
                    GraphCategory before = selectedCategory;
                    selectCategory(categories[i]);
                    if (selectedCategory != before) {
                        playClickSound();
                    }
                }
                return true;
            }
        }

        // List area clicks (scrollbar drag or row select)
        if (mouseX >= listX && mouseX < listX + listW && mouseY >= listY && mouseY < listY + listH) {
            ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
            List<MarketGraphCatalogPacket.ItemSummary> items = cache.hasCatalogFor(townPos)
                    ? itemsIn(cache.getItems(), selectedCategory) : List.of();
            int totalH = items.size() * ROW_HEIGHT;
            int innerH = Math.max(1, listH - 2);
            int maxScroll = Math.max(0, totalH - innerH);
            boolean showScrollbar = maxScroll > 0;
            int scrollbarLeft = listX + listW - SCROLLBAR_WIDTH - 4;
            if (showScrollbar && mouseX >= scrollbarLeft) {
                draggingScrollbar = true;
                dragStartY = (int) mouseY;
                dragStartScroll = scrollOffset;
                return true;
            }
            int idx = ((int) mouseY - (listY + 1) + scrollOffset) / ROW_HEIGHT;
            if (idx >= 0 && idx < items.size()) {
                playClickSound();
                selectResource(items.get(idx).resourceId());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar && button == 0) {
            ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
            int totalH = cache.hasCatalogFor(townPos)
                    ? itemsIn(cache.getItems(), selectedCategory).size() * ROW_HEIGHT : 0;
            int innerH = Math.max(1, listH - 2);
            int maxScroll = Math.max(0, totalH - innerH);
            if (maxScroll > 0) {
                int trackH = Math.max(10, innerH - 2);
                int thumbH = Math.max(14, (int) ((long) trackH * innerH / totalH));
                int thumbTravel = Math.max(1, trackH - thumbH);
                int deltaPx = (int) mouseY - dragStartY;
                scrollOffset = Math.max(0, Math.min(maxScroll,
                        dragStartScroll + (int) ((long) deltaPx * maxScroll / thumbTravel)));
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (mouseX >= listX && mouseX < listX + listW && mouseY >= listY && mouseY < listY + listH) {
            ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
            int totalH = cache.hasCatalogFor(townPos)
                    ? itemsIn(cache.getItems(), selectedCategory).size() * ROW_HEIGHT : 0;
            int innerH = Math.max(1, listH - 2);
            int maxScroll = Math.max(0, totalH - innerH);
            scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (int) Math.signum(delta) * ROW_HEIGHT));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private void playClickSound() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    private void sendCloseIfNeeded() {
        if (sessionOpened && !sessionClosed && townPos != null) {
            sessionClosed = true;
            PlatformAccess.getNetworkMessages().sendToServer(MarketGraphRequestPacket.close(townPos));
        }
    }

    @Override
    public void onClose() {
        sendCloseIfNeeded();
        if (minecraft != null) {
            minecraft.setScreen(parentScreen);
        }
    }

    @Override
    public void removed() {
        sendCloseIfNeeded();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** True once the catalog and selected item's series have arrived (showcase harness). */
    public boolean showcaseHasLoadedSeries() {
        ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
        if (!cache.hasCatalogFor(townPos) || cache.getItems().isEmpty()) {
            return false;
        }
        String target = selectedResourceId != null ? selectedResourceId : cache.getItems().get(0).resourceId();
        return cache.getSeries(target) != null;
    }

    /** Selects a resource by id (showcase harness). */
    public boolean showcaseSelectResource(String resourceId) {
        ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
        if (!cache.hasCatalogFor(townPos) || resourceId == null) {
            return false;
        }
        for (MarketGraphCatalogPacket.ItemSummary item : cache.getItems()) {
            if (item.resourceId().equals(resourceId)) {
                selectResource(resourceId);
                return true;
            }
        }
        return false;
    }

    /** Selects a time range (showcase harness). */
    public void showcaseSetRange(TimeRange range) {
        selectRange(range);
    }

    /** Switches to a category tab (showcase harness). */
    public boolean showcaseSelectCategory(GraphCategory category) {
        selectCategory(category);
        return selectedCategory == category;
    }

    /** Toggles display of other towns' series (showcase harness). */
    public void showcaseSetShowOtherTowns(boolean show) {
        this.showOtherTowns = show;
    }
}
