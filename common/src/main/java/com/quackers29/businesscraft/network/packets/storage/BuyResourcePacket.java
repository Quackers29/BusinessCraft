package com.quackers29.businesscraft.network.packets.storage;

import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.TownMarket;
import com.quackers29.businesscraft.economy.TradePricing;
import com.quackers29.businesscraft.economy.TradeSpread;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.PlayerItemExchange;
import com.quackers29.businesscraft.network.packets.misc.BaseBlockEntityPacket;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.service.TownStockService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Buys items from a town's stock at the town's price plus the spread, paid from the sender's inventory.
 * The request names only the item and count; the server sets the price and checks everything.
 */
public class BuyResourcePacket extends BaseBlockEntityPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(BuyResourcePacket.class);
    /** Most items one purchase can ask for. */
    public static final int MAX_COUNT = 64;
    private static final float WHOLE_UNIT_EPSILON = 1.0e-4f;

    private final String itemId;
    private final int count;

    public BuyResourcePacket(BlockPos pos, String itemId, int count) {
        super(pos);
        this.itemId = itemId;
        this.count = count;
    }

    public BuyResourcePacket(FriendlyByteBuf buf) {
        super(buf);
        this.itemId = buf.readUtf(256);
        this.count = buf.readInt();
    }

    @Override
    public void toBytes(FriendlyByteBuf buf) {
        super.toBytes(buf);
        buf.writeUtf(itemId, 256);
        buf.writeInt(count);
    }

    public static void encode(BuyResourcePacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }

    public static BuyResourcePacket decode(FriendlyByteBuf buf) {
        return new BuyResourcePacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = context.sender();
            if (player == null || pos == null || TradeDesk.refuseIfDisabled(player)) {
                return;
            }
            ResourceId id = ResourceId.tryParse(itemId);
            if (count <= 0 || count > MAX_COUNT || id == null) {
                LOGGER.debug("Rejected BuyResourcePacket from {}: item {} count {}",
                        player.getName().getString(), itemId, count);
                return;
            }
            TradeDesk desk = TradeDesk.open(player, pos);
            if (desk == null || !McIds.exists(id)) {
                return;
            }
            Town town = desk.town();
            String resourceId = TownStockService.idFor(id);
            // Only what the screen offers: a resource's own item, never the currency
            if (resourceId == null || resourceId.equals(desk.currencyId())
                    || !id.equals(TownStockService.itemIdFor(resourceId))) {
                player.sendSystemMessage(Component.literal("The town does not sell that."));
                return;
            }
            if (!GlobalMarket.get().isListed(resourceId)) {
                player.sendSystemMessage(Component.literal(TradeResourcePacket.NOT_TRADED));
                return;
            }
            Item item = McIds.item(id);
            String itemName = item.getDescription().getString();
            float unitValue = TownStockService.unitValue(id);
            float units = count * unitValue;
            if (town.getResourceCount(resourceId) < (long) Math.ceil(units - WHOLE_UNIT_EPSILON)) {
                player.sendSystemMessage(Component.literal(town.getName() + " does not have that much " + itemName + "."));
                desk.townInterface().syncTownData();
                return;
            }
            int cost = TradePricing.purchaseCost(TownMarket.quote(town, resourceId, unitValue).purchaseValue(count)
                    * TradeSpread.forPlayer(player.getUUID(), town).playerPays());
            if (cost >= 0 && !desk.withinBudget(player, cost)) {
                return;
            }
            if (cost < 0 || !PlayerItemExchange.tryTake(player, desk.currency(), cost)) {
                player.sendSystemMessage(Component.literal("You need " + Math.max(cost, 0) + " " + desk.currencyName()
                        + " to buy " + count + " " + itemName + "."));
                return;
            }

            town.getStockService().payCost(resourceId, units);
            town.getStockService().depositItem(McIds.id(desk.currency()), cost);
            PlayerItemExchange.give(player, item, count);
            GlobalMarket.get().recordPlayerPurchase(resourceId, units);

            player.sendSystemMessage(Component.literal("Bought " + count + " " + itemName + " from "
                    + town.getName() + " for " + cost + " " + desk.currencyName() + "."));
            DebugConfig.debug(LOGGER, DebugConfig.TRADE_OPERATIONS, "Player {} bought {} x{} from town {} for {}",
                    player.getName().getString(), itemName, count, town.getName(), cost);

            desk.complete(player, cost);
        });
    }

    public String getItemId() {
        return itemId;
    }

    public int getCount() {
        return count;
    }
}
