package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModelBuilder.Tab;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RequestContractListPacketTest {
    private int savedMaxPage;
    private int savedHistory;

    @BeforeEach
    void configure() {
        savedMaxPage = ConfigLoader.maxContractPageSize;
        savedHistory = ConfigLoader.contractHistoryLimit;
        ConfigLoader.maxContractPageSize = 100;
        ConfigLoader.contractHistoryLimit = 50;
    }

    @AfterEach
    void restore() {
        ConfigLoader.maxContractPageSize = savedMaxPage;
        ConfigLoader.contractHistoryLimit = savedHistory;
    }

    @Test
    void showAllNeverExceedsTheConfiguredPageSize() {
        assertEquals(100, RequestContractListPacket.effectivePageSize(Tab.HISTORY, true, 10, 5000));
        assertEquals(30, RequestContractListPacket.effectivePageSize(Tab.HISTORY, true, 10, 30));
        assertEquals(1, RequestContractListPacket.effectivePageSize(Tab.HISTORY, true, 10, 0));
    }

    @Test
    void historyLimitAndRequestedSizesAreClampedToo() {
        assertEquals(50, RequestContractListPacket.effectivePageSize(Tab.HISTORY, false, 10, 5000));
        ConfigLoader.contractHistoryLimit = 500;
        assertEquals(100, RequestContractListPacket.effectivePageSize(Tab.HISTORY, false, 10, 5000));
        assertEquals(100, RequestContractListPacket.effectivePageSize(Tab.AUCTION, true, 5000, 5000));
    }
}
