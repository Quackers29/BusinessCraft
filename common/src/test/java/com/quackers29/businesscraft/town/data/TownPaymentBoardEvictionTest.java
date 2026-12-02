package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownPaymentBoardEvictionTest {
    private static final int CAP = 100;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    private static UUID add(TownPaymentBoard board) {
        return board.addReward(RewardSource.TOURIST_PAYMENT, List.of(new ItemStack(Items.EMERALD)), "ALL");
    }

    @Test
    void claimedAndExpiredEntriesAreEvictedBeforeOlderUnclaimedOnes() {
        TownPaymentBoard board = new TownPaymentBoard();
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < CAP; i++) {
            ids.add(add(board));
        }
        board.getRewardById(ids.get(50)).orElseThrow().setStatus(ClaimStatus.CLAIMED);
        board.getRewardById(ids.get(60)).orElseThrow().setStatus(ClaimStatus.EXPIRED);

        UUID first = add(board);
        UUID second = add(board);

        assertFalse(board.getRewardById(ids.get(50)).isPresent());
        assertFalse(board.getRewardById(ids.get(60)).isPresent());
        assertTrue(board.getRewardById(ids.get(0)).isPresent(), "oldest unclaimed survives");
        assertTrue(board.getRewardById(first).isPresent());
        assertTrue(board.getRewardById(second).isPresent());
        assertEquals(CAP, board.getAllRewards().size());
    }
}
