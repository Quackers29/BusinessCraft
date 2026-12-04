package com.quackers29.businesscraft.network.packets.storage;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.util.ItemStackTags;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.TownMarket;
import com.quackers29.businesscraft.economy.TradePricing;
import com.quackers29.businesscraft.economy.TradeSpread;
import com.quackers29.businesscraft.menu.TradeMenu;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.PlayerItemExchange;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.network.packets.misc.BaseBlockEntityPacket;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.service.TownStockService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sells the contents of the sender's open {@link TradeMenu} input slot to the town.
 * Server-authoritative: {@code itemToTrade} only states what the client expects to sell.
 */
public class TradeResourcePacket extends BaseBlockEntityPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(TradeResourcePacket.class);
    static final String NOT_TRADED = "Not traded on the market.";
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
            if (player == null || pos == null || itemToTrade.isEmpty() || TradeDesk.refuseIfDisabled(player)) {
                return;
            }
            if (slotId != TradeMenu.SLOT_INPUT || !ServerPacketGuards.isValidItemCount(itemToTrade.getCount())) {
                LOGGER.debug("Rejected TradeResourcePacket from {}: slot {} count {}",
                        player.getName().getString(), slotId, itemToTrade.getCount());
                return;
            }
            // The items sold are the ones in the player's open server-side trade menu.
            TradeDesk desk = TradeDesk.open(player, pos);
            if (desk == null) {
                return;
            }
            TradeMenu menu = desk.menu();
            Town town = desk.town();

            Item soldItem = itemToTrade.getItem();
            String resourceId = TownStockService.idFor(McIds.id(soldItem));
            if (resourceId == null || resourceId.equals(desk.currencyId())) {
                player.sendSystemMessage(Component.literal("The town does not buy its own currency."));
                return;
            }
            if (!GlobalMarket.get().isListed(resourceId)) {
                player.sendSystemMessage(Component.literal(NOT_TRADED));
                return;
            }
            float unitValue = TownStockService.unitValue(McIds.id(soldItem));
            double value = TownMarket.quote(town, resourceId, unitValue).saleValue(itemToTrade.getCount())
                    * TradeSpread.forPlayer(player.getUUID(), town).playerReceives();
            long townFunds = desk.townFunds();
            int offer = TradePricing.saleValue(value, townFunds, EconomyConfig.get().tradingMaxPaymentPerTrade);
            if (offer <= 0) {
                // Nothing is taken, and no budget is used, for a sale that would pay nothing
                player.sendSystemMessage(Component.literal(townFunds <= 0
                        ? town.getName() + " cannot afford to buy anything right now."
                        : "That is worth less than one " + desk.currencyName() + "; sell more at once."));
                return;
            }

            if (!desk.withinBudget(player, offer)) {
                return;
            }

            Settlement settlement = settle(menu.getInputSlot(), itemToTrade, offer);
            if (settlement == null) {
                // Client and server disagree about the input slot, or the stack cannot be sold.
                menu.broadcastFullState();
                return;
            }

            int sold = settlement.sold().getCount();
            int payment = settlement.payment();
            town.getStockService().depositItem(McIds.id(soldItem), sold);
            town.getStockService().payCost(desk.currencyId(), payment * desk.currencyValue());
            int overflow = depositPayment(menu.getOutputSlot(), desk.currency(), payment);
            PlayerItemExchange.give(player, desk.currency(), overflow);
            GlobalMarket.get().recordPlayerSale(resourceId, sold * unitValue);

            String soldName = soldItem.getDescription().getString();
            player.sendSystemMessage(Component.literal("Sold " + sold + " " + soldName + " to "
                    + town.getName() + " for " + payment + " " + desk.currencyName() + "."));
            DebugConfig.debug(LOGGER, DebugConfig.TRADE_OPERATIONS, "Player {} sold {} x{} to town {} for {}",
                    player.getName().getString(), soldName, sold, town.getName(), payment);

            desk.complete(player, payment);
        });
    }

    /** What the server took from the input slot and what it owes for it. */
    record Settlement(ItemStack sold, int payment) {
    }

    /**
     * Removes the requested count from the server's input slot, to be paid {@code payment}. Returns
     * null, leaving the slot untouched, unless the slot holds at least that many of the requested item
     * as a plain stack (town stores keep counts only, so tagged or damaged stacks are not sold).
     */
    static Settlement settle(Slot input, ItemStack requested, int payment) {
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
        return new Settlement(sold, payment);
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

    public ItemStack getItemToTrade() { return itemToTrade; }
    public int getSlotId() { return slotId; }
}
