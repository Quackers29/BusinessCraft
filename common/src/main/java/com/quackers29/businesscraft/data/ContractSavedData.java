package com.quackers29.businesscraft.data;

import com.quackers29.businesscraft.data.codec.ContractCodec;
import com.quackers29.businesscraft.contract.Contract;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public class ContractSavedData extends SavedData {
    private static final Logger LOGGER = LoggerFactory.getLogger(ContractSavedData.class);
    public static final String NAME = "businesscraft_contracts";

    private final List<Contract> activeContracts = new ArrayList<>();

    public ContractSavedData() {
    }

    public List<Contract> getContracts() {
        return activeContracts;
    }

    public static ContractSavedData create() {
        return new ContractSavedData();
    }

    public static ContractSavedData load(CompoundTag tag) {
        ContractSavedData data = new ContractSavedData();

        if (tag.contains("contracts")) {
            ListTag list = tag.getList("contracts", Tag.TAG_COMPOUND);

            for (int i = 0; i < list.size(); i++) {
                Contract contract = ContractCodec.read(list.getCompound(i));
                if (contract != null) {
                    data.activeContracts.add(contract);
                }
            }

        }

        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();

        for (Contract c : activeContracts) {
            list.add(ContractCodec.write(c));
        }

        tag.put("contracts", list);

        LOGGER.debug("Saved {} contracts", activeContracts.size());

        return tag;
    }

    public static ContractSavedData get(net.minecraft.server.level.ServerLevel level) {
        net.minecraft.server.level.ServerLevel anchor = com.quackers29.businesscraft.contract.ContractBoardAnchor
                .resolveAnchorLevel(level);
        return anchor.getDataStorage().computeIfAbsent(ContractSavedData::load, ContractSavedData::create, NAME);
    }
}
