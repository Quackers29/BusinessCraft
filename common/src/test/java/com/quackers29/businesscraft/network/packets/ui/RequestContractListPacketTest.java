package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModelBuilder;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModelBuilder.Tab;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RequestContractListPacketTest {
    @Test
    void showAllNeverExceedsTheMaximumPageSize() {
        assertEquals(100, RequestContractListPacket.effectivePageSize(Tab.HISTORY, true, 10, 5000));
        assertEquals(30, RequestContractListPacket.effectivePageSize(Tab.HISTORY, true, 10, 30));
        assertEquals(1, RequestContractListPacket.effectivePageSize(Tab.HISTORY, true, 10, 0));
    }

    @Test
    void historyLimitAndRequestedSizesAreClampedToo() {
        assertEquals(50, RequestContractListPacket.effectivePageSize(Tab.HISTORY, false, 10, 5000));
        assertEquals(100, RequestContractListPacket.effectivePageSize(Tab.AUCTION, true, 5000, 5000));
    }
}
