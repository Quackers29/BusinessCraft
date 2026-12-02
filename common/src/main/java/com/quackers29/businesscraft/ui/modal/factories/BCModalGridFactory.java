package com.quackers29.businesscraft.ui.modal.factories;

import com.quackers29.businesscraft.town.data.TownLeaderboardData;
import com.quackers29.businesscraft.ui.modal.specialized.BCModalGridScreen;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import com.quackers29.businesscraft.api.ITownDataProvider.VisitHistoryRecord;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.UUID;

/**
 * Factory class for creating common types of modal grid screens
 */
public class BCModalGridFactory {

    /**
     * Common color themes for modal grids
     */
    public static class Themes {
        // BusinessCraft default theme (Bluish)
        public static final int[] BC_DEFAULT = {
            com.quackers29.businesscraft.ui.theme.UiTheme.PANEL,
            com.quackers29.businesscraft.ui.theme.UiTheme.BORDER,
            com.quackers29.businesscraft.ui.theme.UiTheme.GOLD,
            com.quackers29.businesscraft.ui.theme.UiTheme.AQUA,
            com.quackers29.businesscraft.ui.theme.UiTheme.TEXT
        };
    }
    
    /**
     * Create a visitor history screen that displays town visit history
     * 
     * @param title Screen title
     * @param parentScreen Parent screen to return to
     * @param visitHistory List of visit history records
     * @param onCloseCallback Optional callback when closing screen
     * @param townNameLookup Function to convert town UUID to name
     * @return Configured BCModalGridScreen
     */
    public static BCModalGridScreen<VisitHistoryRecord> createVisitorHistoryScreen(
            Component title,
            Screen parentScreen,
            List<VisitHistoryRecord> visitHistory,
            Consumer<BCModalGridScreen<VisitHistoryRecord>> onCloseCallback,
            Function<UUID, String> townNameLookup) {
        return createVisitorHistoryScreen(title, parentScreen, visitHistory, onCloseCallback, townNameLookup, null);
    }

    /**
     * Visitor history with a distance column measured from {@code townPos} to each origin.
     */
    public static BCModalGridScreen<VisitHistoryRecord> createVisitorHistoryScreen(
            Component title,
            Screen parentScreen,
            List<VisitHistoryRecord> visitHistory,
            Consumer<BCModalGridScreen<VisitHistoryRecord>> onCloseCallback,
            Function<UUID, String> townNameLookup,
            BlockPos townPos) {
        
        // Create the screen
        BCModalGridScreen<VisitHistoryRecord> screen = new BCModalGridScreen<>(
            title,
            parentScreen,
            onCloseCallback
        );
        
        // Configure with standard visitor history columns
        screen.addColumn("Time", record -> formatTime(record.getTimestamp()))
              .addColumn("Origin", record -> formatOrigin(record, townNameLookup));
        if (townPos != null) {
            screen.addColumn("Distance", record -> formatVisitDistance(record, townPos));
        }
        screen.addColumn("Count", record -> String.valueOf(record.getCount()))
              .withData(visitHistory)
              .withBackButtonText("Back")
              .withColors(
                  Themes.BC_DEFAULT[0],  // Background
                  Themes.BC_DEFAULT[1],  // Border
                  Themes.BC_DEFAULT[2],  // Title
                  Themes.BC_DEFAULT[3],  // Header
                  Themes.BC_DEFAULT[4]   // Text
              )
              .withAlternatingRowColors(
                  com.quackers29.businesscraft.ui.theme.UiTheme.ROW,
                  com.quackers29.businesscraft.ui.theme.UiTheme.ROW_ALT)
              .withFitToRows(0.72f, 0.62f);
        
        return screen;
    }
    
    // Helper methods
    
    private static String formatVisitDistance(VisitHistoryRecord record, BlockPos townPos) {
        BlockPos origin = record.getOriginPos();
        if (origin == null || origin.equals(BlockPos.ZERO) || townPos == null) {
            return "—";
        }
        return TownLeaderboardData.formatDistance(Math.sqrt(origin.distSqr(townPos)));
    }

    private static String formatTime(long timestamp) {
        SimpleDateFormat timeFormat = new SimpleDateFormat("MM/dd HH:mm");
        return timeFormat.format(new Date(timestamp));
    }
    
    private static String formatOrigin(VisitHistoryRecord record, Function<UUID, String> townNameLookup) {
        // Get town UUID
        UUID townId = record.getOriginTownId();
        
        // Use the lookup function to get the actual town name
        String originName = townNameLookup.apply(townId);
        
        return originName;
    }
}
