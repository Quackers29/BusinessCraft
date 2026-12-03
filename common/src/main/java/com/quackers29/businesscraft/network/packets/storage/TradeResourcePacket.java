package com.quackers29.businesscraft.network.packets.storage;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.util.ItemStackTags;
import com.quackers29.businesscraft.util.BCIds;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.menu.TradeMenu;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.PlayerItemExchange;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.network.packets.misc.BaseBlockEntityPacket;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.service.TownStockService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sells the contents of the sender's open {@link TradeMenu} input slot to the town.
 * Server-authoritative: {@code itemToTrade} only states what the client expects to sell.
 */
public class TradeResourcePacket extends BaseBlockEntityPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(TradeResourcePacket.class);
    private final ItemStack itemToTrade;
    private final int slotId;

    public TradeResourcePacket(BlockPos pos, ItemStack itemToTrade, int slotId) {
        super(pos);
        this.itemToTrade = itemToTrade;
        this.slotId = slotId;
    }

    public TradeResourcePacket(FriendlyByteBuf buf) {
        super(buf);
        this.itemToTrade = buf.readItem();
        this.slotId = buf.readInt();
    }

    @Override
    public void toBytes(FriendlyByteBuf buf) {
        super.toBytes(buf);
        buf.writeItem(itemToTrade);
        buf.writeInt(slotId);
    }

    /**
     * Static encode method needed by ModMessages registration
     */
    public static void encode(TradeResourcePacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }

    /**
     * Static decode method needed by ModMessages registration
     */
    public static TradeResourcePacket decode(FriendlyByteBuf buf) {
        return new TradeResourcePacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = context.sender();
            if (player == null || pos == null || itemToTrade.isEmpty()) {
                return;
            }
            if (!EconomyConfig.get().tradingEnabled) {
                player.sendSystemMessage(Component.literal("Trading is disabled on this server."));
                return;
            }
            if (slotId != TradeMenu.SLOT_INPUT || !ServerPacketGuards.isValidItemCount(itemToTrade.getCount())) {
                LOGGER.debug("Rejected TradeResourcePacket from {}: slot {} count {}",
                        player.getName().getString(), slotId, itemToTrade.getCount());
                return;
            }
            // The items sold are the ones in the player's open server-side trade menu.
            if (!(player.containerMenu instanceof TradeMenu menu) || !pos.equals(menu.getTownBlockPos())
                    || !menu.stillValid(player)) {
                LOGGER.debug("Rejected TradeResourcePacket from {}: no valid trade menu open at {}",
                        player.getName().getString(), pos);
                return;
            }
            ServerLevel serverLevel = player.serverLevel();
            TownInterfaceEntity townInterfaceEntity = LoadedTownAccess.getIfLoadedInReach(player, pos);
            if (townInterfaceEntity == null) {
                return;
            }
            TownManager townManager = TownManager.get(serverLevel);
            Town town = townManager == null ? null : townManager.getTown(townInterfaceEntity.getTownId());
            if (town == null) {
                LOGGER.warn("No town found for town block at position {} for player {}", pos,
                        player.getName().getString());
                return;
            }

            Item currencyItem = resolveCurrencyItem();
            Item soldItem = itemToTrade.getItem();
            String resourceId = TownStockService.idFor(McIds.id(soldItem));
            float unitValue = TownStockService.unitValue(McIds.id(soldItem));
            float unitPrice = GlobalMarket.get().getPrice(resourceId);
            String currencyId = TownStockService.idFor(McIds.id(currencyItem));
            float currencyValue = TownStockService.unitValue(McIds.id(currencyItem));

            Settlement settlement = settle(menu.getInputSlot(), itemToTrade, unitPrice * unitValue,
                    (long) (town.getResourceCount(currencyId) / (double) currencyValue),
                    EconomyConfig.get().tradingMaxPaymentPerTrade);
            if (settlement == null) {
                // Client and server disagree about the input slot, or the stack cannot be sold.
                menu.broadcastFullState();
                return;
            }

            int sold = settlement.sold().getCount();
            town.getStockService().depositItem(McIds.id(soldItem), sold);
            String soldName = soldItem.getDescription().getString();
            int payment = settlement.payment();
            if (payment > 0) {
                town.getStockService().payCost(currencyId, payment * currencyValue);
                int overflow = depositPayment(menu.getOutputSlot(), currencyItem, payment);
                PlayerItemExchange.give(player, currencyItem, overflow);
                GlobalMarket.get().recordTrade(resourceId, sold * unitValue, unitPrice);
                player.sendSystemMessage(Component.literal("Traded " + sold + " " + soldName + " to "
                        + town.getName() + " for " + payment + " " + currencyItem.getDescription().getString() + "."));
                player.sendSystemMessage(Component.literal("§6" + payment + " "
                        + currencyItem.getDescription().getString() + " were deducted from town resources."));
            } else {
                player.sendSystemMessage(Component.literal("Traded " + sold + " " + soldName + " to "
                        + town.getName() + " but received no payment."));
            }

            DebugConfig.debug(LOGGER, DebugConfig.TRADE_OPERATIONS, "Player {} traded {} x{} to town {} for {}",
                    player.getName().getString(), soldName, sold, town.getName(), payment);

            menu.broadcastChanges();
            townManager.markDirty();
            townInterfaceEntity.syncTownData();
        });
    }

    /** What the server took from the input slot and what it owes for it. */
    record Settlement(ItemStack sold, int payment) {
    }

    /**
     * Removes the requested count from the server's input slot. Returns null, leaving the
     * slot untouched, unless the slot holds at least that many of the requested item as a
     * plain stack (town stores keep counts only, so tagged or damaged stacks are not sold).
     */
    static Settlement settle(Slot input, ItemStack requested, float unitPrice, long townCurrency, int maxPayment) {
        if (input == null || requested == null || requested.isEmpty()) {
            return null;
        }
        ItemStack held = input.getItem();
        int count = requested.getCount();
        if (!PlayerItemExchange.isPlainStackOf(held, requested.getItem()) || held.getCount() < count) {
            return null;
        }
        ItemStack sold = input.remove(count);
        if (sold.isEmpty()) {
            return null;
        }
        input.setChanged();
        return new Settlement(sold, computePayment(sold.getCount(), unitPrice, townCurrency, maxPayment));
    }

    /** Whole currency units owed, capped by what the town holds and by the configured per-trade maximum. */
    static int computePayment(int count, float unitPrice, long townCurrency, int maxPayment) {
        double value = (double) count * unitPrice;
        if (!Double.isFinite(value) || value < 1.0D || townCurrency <= 0 || maxPayment <= 0) {
            return 0;
        }
        return (int) Math.min(Math.min((long) value, townCurrency), maxPayment);
    }

    /** Puts as much of the payment as fits into the output slot and returns the remainder. */
    static int depositPayment(Slot output, Item currency, int amount) {
        ItemStack present = output.getItem();
        ItemStack unit = new ItemStack(currency);
        if (!present.isEmpty() && !ItemStackTags.isSameItemSameData(present, unit)) {
            return amount;
        }
        int already = present.isEmpty() ? 0 : present.getCount();
        int fits = Math.max(0, Math.min(amount, unit.getMaxStackSize() - already));
        if (fits > 0) {
            output.set(new ItemStack(currency, already + fits));
        }
        return amount - fits;
    }

    private static Item resolveCurrencyItem() {
        ResourceLocation location = BCIds.tryParse(EconomyConfig.get().currencyItem);
        Item configured = location == null ? Items.AIR : BuiltInRegistries.ITEM.get(location);
        if (configured == Items.AIR) {
            LOGGER.warn("Configured currency item '{}' not found, defaulting to Emerald", EconomyConfig.get().currencyItem);
            return Items.EMERALD;
        }
        return configured;
    }

    public ItemStack getItemToTrade() { return itemToTrade; }
    public int getSlotId() { return slotId; }
}
