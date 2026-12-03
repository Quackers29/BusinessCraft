package com.quackers29.businesscraft.data;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.contract.ContractBoardAnchor;
import com.quackers29.businesscraft.economy.TradeLimitLedger;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/** The world's daily trade counts, stored on the overworld so every dimension shares one limit. */
public class TradeLimitSavedData extends SavedData {
    public static final String NAME = "businesscraft_trade_limits";

    private final TradeLimitLedger ledger = new TradeLimitLedger();

    public static TradeLimitSavedData load(CompoundTag tag) {
        TradeLimitSavedData data = new TradeLimitSavedData();
        ListTag list = tag.getList("players", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            data.ledger.restore(entry.getUUID("player"),
                    new TradeLimitLedger.Usage(entry.getLong("day"), entry.getInt("trades")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        ledger.entries().forEach((player, usage) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("player", player);
            entry.putLong("day", usage.day());
            entry.putInt("trades", usage.trades());
            list.add(entry);
        });
        tag.put("players", list);
        return tag;
    }

    public static TradeLimitSavedData get(ServerLevel level) {
        return ContractBoardAnchor.resolveAnchorLevel(level).getDataStorage()
                .computeIfAbsent(TradeLimitSavedData::load, TradeLimitSavedData::new, NAME);
    }

    public static long today(ServerLevel level) {
        return TradeLimitLedger.dayOf(ContractBoardAnchor.resolveAnchorLevel(level).getGameTime());
    }

    public static boolean canTrade(ServerLevel level, UUID player) {
        return get(level).ledger.canTrade(player, today(level), EconomyConfig.get().tradingDailyLimitPerPlayer);
    }

    public static void record(ServerLevel level, UUID player) {
        TradeLimitSavedData data = get(level);
        data.ledger.record(player, today(level));
        data.setDirty();
    }

    public static TradingViewModel.Allowance allowance(ServerLevel level, UUID player) {
        return TradingViewModel.Allowance.of(EconomyConfig.get().tradingDailyLimitPerPlayer,
                get(level).ledger.used(player, today(level)));
    }
}
