package com.quackers29.businesscraft.ui.managers;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.packets.town.SetTownNamePacket;
import com.quackers29.businesscraft.ui.builders.BCComponentFactory;
import com.quackers29.businesscraft.ui.modal.core.BCPopupScreen;
import com.quackers29.businesscraft.ui.screens.BaseTownScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.client.player.LocalPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.debug.DebugConfig;

/**
 * Manages town name popup creation and handling.
 * Extracted from TownInterfaceScreen to improve code organization.
 * Now supports both static and instance-based usage.
 */
public class TownNamePopupManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownNamePopupManager.class);
    
    private final BaseTownScreen<?> screen;
    private BCPopupScreen activePopup;
    
    /**
     * Creates a new TownNamePopupManager for instance-based usage.
     * 
     * @param screen The parent screen
     */
    public TownNamePopupManager(BaseTownScreen<?> screen) {
        this.screen = screen;
        DebugConfig.debug(LOGGER, DebugConfig.UI_MANAGERS, "TownNamePopupManager instance created");
    }
    
    /**
     * Shows the change town name popup using the screen's context.
     */
    public void showChangeTownNamePopup() {
        try {
            if (screen.getMenu() == null) {
                throw new IllegalStateException("Screen menu is not available");
            }
            
            String currentTownName = getCurrentTownName();
            BlockPos blockPos = screen.getMenu().getBlockPos();
            
            if (blockPos == null) {
                throw new IllegalStateException("Block position is not available");
            }
            
            // Create the popup
            activePopup = BCComponentFactory.createStringInputPopup(
                "Change Town Name", 
                currentTownName, // Initial value
                result -> {
                    // Handle the result
                    if (result.isConfirmed()) {
                        TownNameInput.normalize(result.getStringValue()).ifPresentOrElse(newName -> {
                            // Send packet to update town name on the server
                            PlatformAccess.getNetworkMessages().sendToServer(
                                new SetTownNamePacket(blockPos, newName)
                            );

                            // Provide immediate client-side feedback
                            TownNamePopupManager.sendChatMessage("Changing town name to: " + newName);
                        }, () -> TownNamePopupManager.sendChatMessage("Town name cannot be blank"));
                    }

                    closeActivePopup();
                }
            );
            
            // Set the popup as active for rendering
            if (activePopup != null) {
                screen.setActivePopup(activePopup);
                activePopup.focusInput(); // Focus the input field for immediate typing
                DebugConfig.debug(LOGGER, DebugConfig.UI_MANAGERS, "Town name popup set as active with input focused");
            }
            
        } catch (Exception e) {
            LOGGER.error("Failed to show change town name popup", e);
            screen.sendChatMessage("Unable to open town name editor");
        }
    }
    
    /**
     * Gets the current town name from the screen's cache, or from the menu.
     */
    private String getCurrentTownName() {
        if (screen instanceof com.quackers29.businesscraft.ui.screens.town.TownInterfaceScreen townScreen) {
            return townScreen.getCachedTownName();
        }
        return screen.getMenu().getTownName();
    }
    
    /**
     * Gets the currently active popup, if any.
     * 
     * @return The active popup or null
     */
    public BCPopupScreen getActivePopup() {
        return activePopup;
    }
    
    /**
     * Closes the active popup if one exists.
     */
    public void closeActivePopup() {
        if (activePopup != null) {
            activePopup = null;
            screen.setActivePopup(null);
            DebugConfig.debug(LOGGER, DebugConfig.UI_MANAGERS, "Active popup closed");
        }
    }
    
    /**
     * Performs cleanup when the manager is no longer needed.
     */
    public void cleanup() {
        closeActivePopup();
        DebugConfig.debug(LOGGER, DebugConfig.UI_MANAGERS, "TownNamePopupManager cleanup completed");
    }
    
    /**
     * Helper method to send a chat message to the player.
     * 
     * @param message The message to send
     */
    private static void sendChatMessage(String message) {
        com.quackers29.businesscraft.api.ClientHelper clientHelper = PlatformAccess.getClient();
        if (clientHelper != null) {
            Object playerObj = clientHelper.getClientPlayer();
            if (playerObj instanceof LocalPlayer player) {
                player.displayClientMessage(Component.literal(message), false);
            }
        }
    }
}
