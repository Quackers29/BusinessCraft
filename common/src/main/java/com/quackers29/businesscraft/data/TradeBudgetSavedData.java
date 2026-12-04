package com.quackers29.businesscraft.data;

import com.quackers29.businesscraft.contract.ContractBoardAnchor;
import com.quackers29.businesscraft.economy.TradeBudget;
import com.quackers29.businesscraft.economy.TradeBudgetLedger;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/** Today's trading against each town's budget, stored on the overworld so every dimension shares one day. */
public class TradeBudgetSavedData extends SavedData {
    public static final String NAME = "businesscraft_trade_budgets";

    private final TradeBudgetLedger ledger = new TradeBudgetLedger();

    public static TradeBudgetSavedData load(CompoundTag tag) {
        TradeBudgetSavedData data = new TradeBudgetSavedData();
        ListTag list = tag.getList("budgets", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            data.ledger.restore(new TradeBudgetLedger.Key(entry.getUUID("player"), entry.getUUID("town")),
                    new TradeBudgetLedger.Usage(entry.getLong("day"), entry.getInt("spent")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        ledger.entries().forEach((key, usage) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("player", key.player());
            entry.putUUID("town", key.town());
            entry.putLong("day", usage.day());
            entry.putInt("spent", usage.spent());
            list.add(entry);
        });
        tag.put("budgets", list);
        return tag;
    }

    public static TradeBudgetSavedData get(ServerLevel level) {
        return ContractBoardAnchor.resolveAnchorLevel(level).getDataStorage()
                .computeIfAbsent(TradeBudgetSavedData::load, TradeBudgetSavedData::new, NAME);
    }

    public static long today(ServerLevel level) {
        return TradeBudgetLedger.dayOf(ContractBoardAnchor.resolveAnchorLevel(level).getGameTime());
    }

    /** The town's budget for a day right now, from how full its store of the currency is. */
    public static int dailyBudget(Town town, String currencyId) {
        return TradeBudget.daily(town.getResourceCount(currencyId), town.getStorageCap(currencyId));
    }

    public static int spent(ServerLevel level, UUID player, UUID town) {
        return get(level).ledger.spent(player, town, today(level));
    }

    public static int remaining(ServerLevel level, UUID player, Town town, String currencyId) {
        return get(level).ledger.remaining(player, town.getId(), today(level), dailyBudget(town, currencyId));
    }

    public static void record(ServerLevel level, UUID player, UUID town, int value) {
        TradeBudgetSavedData data = get(level);
        data.ledger.record(player, town, today(level), value);
        data.setDirty();
    }
}
