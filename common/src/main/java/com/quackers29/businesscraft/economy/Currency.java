package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.mc.McIds;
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
        return formattedAmount + " " + (amount == 1.0 ? name() : plural(name()));
    }

    /** As {@link #amount(String, double)}, reading the amount back from its text; plural if it does not parse. */
    public static String amount(String formattedAmount) {
        double value;
        try {
            value = Double.parseDouble(formattedAmount.trim());
        } catch (RuntimeException e) {
            value = Double.NaN;
        }
        return amount(formattedAmount, value);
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
