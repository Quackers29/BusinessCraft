package com.quackers29.businesscraft.client;

import com.quackers29.businesscraft.api.EventCallbacks;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.RenderHelper;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

import java.util.*;

public class TownDebugOverlay {
    private static boolean visible = false;
    private static final int BACKGROUND_COLOR = 0x80000000;
    private static final int HEADER_COLOR = 0xFFFFAA00;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    private static final int WARNING_COLOR = 0xFFFF5555;
    private static final int LINES_PER_TOWN = 5;

    private static List<TownDebugData> townData = new ArrayList<>();
    private static int ticksSinceRequest = 0;
    private static int scrollOffset = 0;
    /** Furthest scroll for the last drawn frame; 0 while everything fits. */
    private static int maxScroll = 0;

    static {
        ClientStateReset.register("townDebugOverlay", TownDebugOverlay::reset);
    }

    public static void toggleVisibility() {
        if (visible) {
            visible = false;
        } else {
            show();
            refreshData();
        }
    }

    static void show() {
        visible = true;
        scrollOffset = 0;
    }

    /** Hides the overlay and forgets everything received from the server. */
    static void reset() {
        visible = false;
        townData = new ArrayList<>();
        ticksSinceRequest = 0;
        scrollOffset = 0;
        maxScroll = 0;
    }

    public static void refreshData() {
        ticksSinceRequest = 0;
        TownDebugNetwork.requestTownData();
    }

    /**
     * Counts one tick and says whether to ask again. Timed from the last request, not the last
     * answer: the server never answers a player without permission.
     */
    static boolean refreshDue(int intervalTicks) {
        if (++ticksSinceRequest < intervalTicks) {
            return false;
        }
        ticksSinceRequest = 0;
        return true;
    }

    public static void setTownData(List<TownDebugData> data) {
        townData = data;
    }

    static int townCount() {
        return townData.size();
    }

    public static boolean isVisible() {
        return visible;
    }

    public static void initialize() {
        PlatformAccess.getEvents().registerMouseScrollCallback(TownDebugOverlay::onMouseScroll);
        PlatformAccess.getEvents().registerClientTickCallback(TownDebugOverlay::onClientTick);

        RenderHelper renderHelper = PlatformAccess.getRender();
        if (renderHelper != null) {
            renderHelper.registerOverlay("town_debug", (guiGraphics, partialTick, screenWidth, screenHeight) -> {
                if (guiGraphics instanceof net.minecraft.client.gui.GuiGraphics gfx) {
                    renderOverlay(gfx, partialTick, screenWidth, screenHeight);
                }
            });
        }
    }

    private static void renderOverlay(GuiGraphics guiGraphics, float partialTick, int screenWidth, int screenHeight) {
        com.quackers29.businesscraft.api.ClientHelper clientHelper = PlatformAccess.getClient();
        if (clientHelper == null)
            return;

        Object minecraftObj = clientHelper.getMinecraft();
        if (!(minecraftObj instanceof net.minecraft.client.Minecraft minecraft))
            return;

        if (!visible || minecraft.options.hideGui) {
            return;
        }

        Object fontObj = clientHelper.getFont();
        if (!(fontObj instanceof Font font))
            return;

        int lineHeight = font.lineHeight + 1;
        maxScroll = Math.max(0, contentHeight(townData.size(), lineHeight) - screenHeight);
        scrollOffset = Math.min(scrollOffset, maxScroll);
        int y = 5 - scrollOffset; // Apply scroll offset to starting position
        int leftMargin = 5;

        guiGraphics.fill(2, 2, screenWidth - 2, 2 + lineHeight + 3, BACKGROUND_COLOR);

        guiGraphics.drawString(font,
                Component.literal("BusinessCraft Town Debug Overlay")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                leftMargin, 5, HEADER_COLOR, false);
        y += lineHeight + 8;

        if (townData.isEmpty()) {
            if (y + scrollOffset >= 0 && y <= screenHeight) { // Only render if in view
                guiGraphics.fill(2, y, screenWidth - 2, y + lineHeight + 3, BACKGROUND_COLOR);
                guiGraphics.drawString(font,
                        Component.literal("No town data available. Server out of range or not running?")
                                .withStyle(ChatFormatting.RED),
                        leftMargin, y, WARNING_COLOR, false);
            }
            return;
        }

        for (TownDebugData town : townData) {
            if (y + lineHeight < 0) {
                y += lineHeight + 2;
                y += (lineHeight * LINES_PER_TOWN);
                y += 5;
                continue;
            }

            if (y > screenHeight) {
                break;
            }

            guiGraphics.fill(2, y, screenWidth - 2, y + lineHeight + 3, BACKGROUND_COLOR);
            guiGraphics.drawString(font,
                    Component.literal("Town: " + town.name + " (" + town.id + ")").withStyle(ChatFormatting.YELLOW),
                    leftMargin, y, HEADER_COLOR, false);
            y += lineHeight + 2;

            String[] dataLines = {
                    "Position: " + town.position,
                    "Population: " + town.population,
                    "Tourist Spawning: " + (town.touristSpawningEnabled ? "Enabled" : "Disabled") +
                            " | Can Spawn: " + (town.canSpawnTourists ? "Yes" : "No"),
                    "Path: " + (town.pathStart != null ? town.pathStart : "None") + " → " +
                            (town.pathEnd != null ? town.pathEnd : "None"),
                    "Total Visitors: " + town.totalVisitors
            };

            for (String line : dataLines) {
                if (y >= 0 && y <= screenHeight) {
                    guiGraphics.fill(2, y, screenWidth - 2, y + lineHeight, BACKGROUND_COLOR);
                    guiGraphics.drawString(font, line, leftMargin + 10, y, TEXT_COLOR, false);
                }
                y += lineHeight;
            }

            y += 5;
        }

        if (scrollOffset > 0) {
            guiGraphics.fill(screenWidth - 20, 2 + lineHeight + 3, screenWidth - 5, 2 + lineHeight + 10, 0xAAFFFFFF);
        }
    }

    private static boolean onMouseScroll(double scrollDelta) {
        // Leave the wheel to an open screen, and to the hotbar when there is nothing to scroll.
        if (!visible || maxScroll <= 0 || isScreenOpen()) {
            return false;
        }
        scrollOffset = scrolled(scrollOffset, scrollDelta, ConfigLoader.debugOverlayScrollStep, maxScroll);
        return true;
    }

    static int scrolled(int offset, double delta, int step, int max) {
        return Math.max(0, Math.min(max, offset - (int) (delta * step)));
    }

    /** Height of the drawn list, from the top of the screen. */
    static int contentHeight(int towns, int lineHeight) {
        int header = 5 + lineHeight + 8;
        int perTown = lineHeight + 2 + lineHeight * LINES_PER_TOWN + 5;
        return header + towns * perTown;
    }

    static boolean isScreenOpen() {
        com.quackers29.businesscraft.api.ClientHelper clientHelper = PlatformAccess.getClient();
        return clientHelper != null && clientHelper.getCurrentScreen() != null;
    }

    private static void onClientTick() {
        if (!visible) {
            return;
        }
        com.quackers29.businesscraft.api.ClientHelper clientHelper = PlatformAccess.getClient();
        if (clientHelper != null && clientHelper.getClientLevel() != null && clientHelper.getClientPlayer() != null
                && refreshDue(ConfigLoader.debugOverlayRefreshTicks)) {
            refreshData();
        }
    }

    public static class TownDebugData {
        public String id;
        public String name;
        public String position;
        public int population;

        public boolean touristSpawningEnabled;
        public boolean canSpawnTourists;
        public String pathStart;
        public String pathEnd;
        public int totalVisitors;

        public TownDebugData(String id, String name, String position, int population,
                boolean touristSpawningEnabled, boolean canSpawnTourists,
                String pathStart, String pathEnd, int totalVisitors) {
            this.id = id;
            this.name = name;
            this.position = position;
            this.population = population;

            this.touristSpawningEnabled = touristSpawningEnabled;
            this.canSpawnTourists = canSpawnTourists;
            this.pathStart = pathStart;
            this.pathEnd = pathEnd;
            this.totalVisitors = totalVisitors;
        }
    }
}
