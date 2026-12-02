package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModelBuilder;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModelBuilder.ContractListResult;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModelBuilder.Tab;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Phase 2 Group B regression tests for history retention / scoped sync (B4) and list paging (B5). */
class ContractHistoryAndPagingTest {

    private static final UUID ISSUER = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private final int savedMaxHistory = ConfigLoader.contractMaxStoredHistory;

    @AfterEach
    void tearDown() {
        ConfigLoader.contractMaxStoredHistory = savedMaxHistory;
    }

    private static SellContract contract(boolean delivered) {
        SellContract sc = new SellContract(ISSUER, "Seller", 60_000L, "iron", 10, 1f);
        sc.setDelivered(delivered);
        return sc;
    }

    private static List<Contract> deliveredHistory(int count) {
        List<Contract> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            SellContract sc = contract(true);
            // creation time is the only ordering; make it strictly increasing without sleeping
            net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
            sc.save(tag);
            tag.putLong("creationTime", 1_000L + i);
            list.add(new SellContract(tag));
        }
        return list;
    }

    // --- B4: bounded history ---

    @Test
    void B4_prune_keepsOnlyTheNewestDeliveredContracts() {
        List<Contract> all = deliveredHistory(5);
        Contract oldest = all.get(0);
        Contract newest = all.get(4);

        List<Contract> removed = ContractHistoryPruner.prune(all, 3);

        assertEquals(2, removed.size());
        assertEquals(3, all.size());
        assertFalse(all.contains(oldest));
        assertTrue(all.contains(newest));
    }

    @Test
    void B4_prune_neverTouchesActiveContracts() {
        List<Contract> all = deliveredHistory(4);
        SellContract active = contract(false);
        all.add(active);

        ContractHistoryPruner.prune(all, 1);

        assertTrue(all.contains(active));
        assertEquals(2, all.size());
    }

    @Test
    void B4_boardTickPrunesToTheConfiguredLimit() {
        ConfigLoader.contractMaxStoredHistory = 2;
        ContractBoard board = ContractBoard.headless(id -> null);
        for (Contract c : deliveredHistory(6)) {
            board.addContract(c);
        }

        board.tick(null);

        assertEquals(2, board.getContracts().size());
    }

    @Test
    void B4_retentionIsConfigurable() {
        assertTrue(ConfigLoader.contractMaxStoredHistory >= 1, "default retention must be a sensible positive count");
    }

    @Test
    void B4_updatesGoOnlyToPlayersViewingTheBoard() {
        List<String> players = List.of("viewer", "bystander", "viewer2");

        List<String> recipients = ContractBoard.filterViewers(players, p -> p.startsWith("viewer"));

        assertEquals(List.of("viewer", "viewer2"), recipients);
    }

    // --- B5: paging cannot overflow ---

    private static List<Contract> history(int count) {
        return deliveredHistory(count);
    }

    @Test
    void B5_showAllWithPageAboveZero_doesNotOverflow() {
        List<Contract> all = history(3);

        // The old "show all" sent Integer.MAX_VALUE as the page size: page 2 * MAX_VALUE wrapped negative.
        ContractListResult result = assertDoesNotThrow(() -> ContractSummaryViewModelBuilder.build(
                all, Tab.HISTORY, 2, Integer.MAX_VALUE, null, System.currentTimeMillis()));

        assertTrue(result.contracts().isEmpty());
        assertEquals(3, result.totalCount());
    }

    @Test
    void B5_hugePageAndPageSize_returnEmptyPage() {
        List<Contract> all = history(3);

        ContractListResult result = assertDoesNotThrow(() -> ContractSummaryViewModelBuilder.build(
                all, Tab.HISTORY, Integer.MAX_VALUE, Integer.MAX_VALUE, null, System.currentTimeMillis()));

        assertTrue(result.contracts().isEmpty());
        assertFalse(result.hasMore());
    }

    @Test
    void B5_showAllPageZero_returnsEverything() {
        List<Contract> all = history(3);

        ContractListResult result = ContractSummaryViewModelBuilder.build(
                all, Tab.HISTORY, 0, Integer.MAX_VALUE, null, System.currentTimeMillis());

        assertEquals(3, result.contracts().size());
        assertFalse(result.hasMore());
    }

    @Test
    void B5_negativePage_isClampedToFirstPage() {
        List<Contract> all = history(3);

        ContractListResult result = ContractSummaryViewModelBuilder.build(
                all, Tab.HISTORY, -4, 2, null, System.currentTimeMillis());

        assertEquals(0, result.page());
        assertEquals(2, result.contracts().size());
        assertTrue(result.hasMore());
    }
}
