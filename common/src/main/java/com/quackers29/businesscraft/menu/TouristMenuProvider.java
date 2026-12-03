package com.quackers29.businesscraft.menu;

import com.quackers29.businesscraft.entity.TouristEntity;
import com.quackers29.businesscraft.entity.TouristNames;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jetbrains.annotations.Nullable;

/**
 * Opens {@link TouristMenu} and sends the journey snapshot with it.
 */
public final class TouristMenuProvider implements MenuProvider, OpeningDataWriter {
    private final TouristEntity tourist;
    private TouristScreenData snapshot;

    public TouristMenuProvider(TouristEntity tourist) {
        this.tourist = tourist;
    }

    @Override
    public Component getDisplayName() {
        tourist.ensurePersonalName();
        String name = tourist.getPersonalName();
        if (TouristNames.isPlaceholder(name)) {
            name = "Tourist";
        }
        return Component.literal(name);
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new TouristMenu(containerId, inventory, tourist, snapshot());
    }

    @Override
    public void writeOpeningData(FriendlyByteBuf buf) {
        snapshot().write(buf);
    }

    /** Captured once, so the server menu and the client hold the same trade rows. */
    private TouristScreenData snapshot() {
        if (snapshot == null) {
            // saved offers may predate a tourist_trades.csv change
            tourist.refreshOffersWithLiveData();
            snapshot = TouristScreenData.capture(tourist);
        }
        return snapshot;
    }
}
