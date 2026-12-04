package com.quackers29.businesscraft.network.packets.storage;

import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.data.TradeBudgetSavedData;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.menu.TradeMenu;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.service.TownStockService;
import com.quackers29.businesscraft.util.BCIds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The server-side checks every manual trade passes, and what it does once it has gone through.
 */
record TradeDesk(TradeMenu menu, TownInterfaceEntity townInterface, TownManager townManager, Town town,
        Item currency) {
    private static final Logger LOGGER = LoggerFactory.getLogger(TradeDesk.class);

    static boolean refuseIfDisabled(ServerPlayer player) {
        if (EconomyConfig.get().tradingEnabled) {
            return false;
        }
        player.sendSystemMessage(Component.literal("Trading is disabled on this server."));
        return true;
    }

    /**
     * The desk for a player trading at {@code pos}: their trade menu is open there and the town is in
     * reach. Null otherwise.
     */
    static TradeDesk open(ServerPlayer player, BlockPos pos) {
        if (!(player.containerMenu instanceof TradeMenu menu) || !pos.equals(menu.getTownBlockPos())
                || !menu.stillValid(player)) {
            LOGGER.debug("Rejected trade from {}: no valid trade menu open at {}", player.getName().getString(), pos);
            return null;
        }
        TownInterfaceEntity townInterface = LoadedTownAccess.getIfLoadedInReach(player, pos);
        if (townInterface == null) {
            return null;
        }
        TownManager townManager = TownManager.get(player.serverLevel());
        Town town = townManager == null ? null : townManager.getTown(townInterface.getTownId());
        if (town == null) {
            LOGGER.warn("No town found for town block at position {} for player {}", pos,
                    player.getName().getString());
            return null;
        }
        return new TradeDesk(menu, townInterface, townManager, town, resolveCurrencyItem());
    }

    /** The ledger id of the currency. */
    String currencyId() {
        return TownStockService.idFor(McIds.id(currency));
    }

    /** Ledger units one currency item is worth. */
    float currencyValue() {
        return TownStockService.unitValue(McIds.id(currency));
    }

    /** Whole currency items the town can pay out. */
    long townFunds() {
        return (long) (town.getResourceCount(currencyId()) / (double) currencyValue());
    }

    String currencyName() {
        return currency.getDescription().getString();
    }

    /**
     * Whether a trade worth {@code value} currency items fits what is left of the player's budget at
     * this town today. Tells the player when it does not.
     */
    boolean withinBudget(ServerPlayer player, int value) {
        int left = TradeBudgetSavedData.remaining(player.serverLevel(), player.getUUID(), town, currencyId());
        if (value <= left) {
            return true;
        }
        player.sendSystemMessage(Component.literal("That trade is worth " + value + " " + currencyName()
                + ", but your budget with " + town.getName() + " has " + left + " left today."));
        townInterface.syncTownData();
        return false;
    }

    /** Counts the trade's value against the player's day, then saves and syncs the result. */
    void complete(ServerPlayer player, int value) {
        TradeBudgetSavedData.record(player.serverLevel(), player.getUUID(), town.getId(), value);
        menu.broadcastChanges();
        townManager.markDirty();
        townInterface.syncTownData();
    }

    private static Item resolveCurrencyItem() {
        ResourceLocation location = BCIds.tryParse(EconomyConfig.get().currencyItem);
        Item configured = location == null ? Items.AIR : BuiltInRegistries.ITEM.get(location);
        if (configured == Items.AIR) {
            LOGGER.warn("Configured currency item '{}' not found, defaulting to Emerald",
                    EconomyConfig.get().currencyItem);
            return Items.EMERALD;
        }
        return configured;
    }
}
