package com.quackers29.businesscraft.mc;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.town.service.TownStockService;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The one currency of the mod. It is the item that the {@code money} row of {@code items.csv}
 * maps to (emerald by default), so a modpack changes the currency by editing that one line.
 * Town treasuries, escrow and prices are kept in the {@code money} ledger; fares, courier
 * rewards, trades and every label pay out or name this item.
 */
public final class Currency {
    /** The {@code items.csv} resource that is the currency. */
    public static final String MONEY = "money";

    private Currency() {
    }

    /**
     * The currency item: the canonical item of the {@code money} resource, or emerald when that
     * row is missing or names an unknown item.
     */
    public static ResourceId itemId() {
        ResourceType money = ResourceRegistry.get(MONEY);
        ResourceId id = money != null ? money.getCanonicalItemId() : null;
        if (id == null || ResourceId.AIR.equals(id) || ResourceId.EMERALD.equals(id)) {
            return ResourceId.EMERALD;
        }
        if (PlatformAccess.registry == null || !McIds.exists(id)) {
            return ResourceId.EMERALD;
        }
        return id;
    }

    /** The currency as a Minecraft item. Emerald needs no registry lookup, so a payout cannot be lost. */
    public static Item item() {
        ResourceId id = itemId();
        if (ResourceId.EMERALD.equals(id)) {
            return Items.EMERALD;
        }
        Item item = McIds.item(id);
        return item != null ? item : Items.EMERALD;
    }

    /** The town ledger id currency is counted under ({@code money} with the bundled files). */
    public static String ledgerId() {
        return TownStockService.idFor(itemId());
    }

    /** Ledger units one currency item is worth (1 with the bundled files). */
    public static float unitValue() {
        return TownStockService.unitValue(itemId());
    }

    /** A stack of {@code count} currency items for a payout. */
    public static ItemStack stack(int count) {
        return new ItemStack(item(), count);
    }

    /** Whether a stack is the currency item. */
    public static boolean is(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(item());
    }

    /** The currency item's name, singular (for example "Emerald"). */
    public static String name() {
        return item().getDescription().getString();
    }

    /** The currency's name for {@code amount} of it: "1 Emerald", "12 Emeralds", "0.5 Emeralds". */
    public static String amount(String formattedAmount, double amount) {
        return label(formattedAmount, amount, name());
    }

    /**
     * The item a currency id received from the server names, for client screens: the server's
     * currency wins over this side's own {@code items.csv}. Falls back to {@link #item()} when the
     * id is missing or not a registered item.
     */
    public static Item itemOrDefault(String itemId) {
        ResourceId id = itemId == null ? null : ResourceId.tryParse(itemId);
        if (id == null || ResourceId.AIR.equals(id)) {
            return item();
        }
        if (ResourceId.EMERALD.equals(id)) {
            return Items.EMERALD;
        }
        Item item = PlatformAccess.registry == null ? null : McIds.item(id);
        return item != null && item != Items.AIR ? item : item();
    }

    /** As {@link #amount(String)}, naming {@code currency} instead of this side's currency. */
    public static String amount(String formattedAmount, Item currency) {
        return label(formattedAmount, parse(formattedAmount), currency.getDescription().getString());
    }

    private static String label(String formattedAmount, double amount, String name) {
        return formattedAmount + " " + (amount == 1.0 ? name : plural(name));
    }

    private static double parse(String formattedAmount) {
        try {
            return Double.parseDouble(formattedAmount.trim());
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    /** As {@link #amount(String, double)}, reading the amount back from its text; plural if it does not parse. */
    public static String amount(String formattedAmount) {
        return amount(formattedAmount, parse(formattedAmount));
    }

    /** A per-unit price label, for example "0.5 Emeralds/unit". */
    public static String perUnit(String formattedPrice) {
        return formattedPrice + " " + plural(name()) + "/unit";
    }

    /** English plural of an item name; names already ending in "s" are left alone. */
    static String plural(String name) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        return name.endsWith("s") || name.endsWith("S") ? name : name + "s";
    }
}
