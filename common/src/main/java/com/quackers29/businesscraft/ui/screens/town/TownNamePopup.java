package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.packets.town.SetTownNamePacket;
import com.quackers29.businesscraft.ui.builders.BCComponentFactory;
import com.quackers29.businesscraft.ui.modal.core.BCPopupScreen;
import net.minecraft.core.BlockPos;
import java.util.Optional;

/** The rename popup shown over the town screen. */
final class TownNamePopup {
    private final TownInterfaceScreen screen;

    TownNamePopup(TownInterfaceScreen screen) {
        this.screen = screen;
    }

    /** The trimmed name, or empty when nothing but whitespace was typed. Length and character rules stay with the server. */
    static Optional<String> normalize(String typed) {
        if (typed == null || typed.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(typed.strip());
    }

    void show() {
        BlockPos blockPos = screen.getMenu().getBlockPos();
        BCPopupScreen popup = BCComponentFactory.createStringInputPopup(
                "Change Town Name",
                screen.getCachedTownName(),
                result -> {
                    if (result.isConfirmed()) {
                        normalize(result.getStringValue()).ifPresentOrElse(newName -> {
                            PlatformAccess.getNetworkMessages().sendToServer(
                                    new SetTownNamePacket(blockPos, newName));
                            // Immediate client-side feedback
                            screen.sendChatMessage("Changing town name to: " + newName);
                        }, () -> screen.sendChatMessage("Town name cannot be blank"));
                    }
                    close();
                });
        screen.setActivePopup(popup);
        popup.focusInput();
    }

    void close() {
        screen.setActivePopup(null);
    }
}
