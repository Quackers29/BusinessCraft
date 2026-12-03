package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.menu.TownViewMenu;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownViewersTest {
    private static final BlockPos HERE = new BlockPos(1, 64, 1);
    private static final BlockPos ELSEWHERE = new BlockPos(9, 64, 9);

    private static final class Player {
        final UUID id = UUID.randomUUID();
        Object menu;

        Player(Object menu) {
            this.menu = menu;
        }
    }

    private static TownViewMenu menuAt(BlockPos pos) {
        return new TownViewMenu() {
            @Override
            public BlockPos getViewedTownPos() {
                return pos;
            }
        };
    }

    private static List<Player> newcomers(TownViewers tracker, List<Player> players) {
        return tracker.takeNewcomers(TownViewers.of(players, p -> p.menu, HERE), p -> p.id, p -> p.menu);
    }

    @Test
    void onlyPlayersWithThisTownOpenAreViewers() {
        Player here = new Player(menuAt(HERE));
        Player other = new Player(menuAt(ELSEWHERE));
        Player bystander = new Player(new Object());
        Player unknown = new Player(menuAt(null));

        assertEquals(List.of(here),
                TownViewers.of(List.of(here, other, bystander, unknown), p -> p.menu, HERE));
    }

    @Test
    void aViewerGetsOneFullSetPerOpenedMenu() {
        TownViewers tracker = new TownViewers();
        Player player = new Player(menuAt(HERE));

        assertEquals(List.of(player), newcomers(tracker, List.of(player)));
        assertEquals(List.of(), newcomers(tracker, List.of(player)));

        player.menu = menuAt(HERE);
        assertEquals(List.of(player), newcomers(tracker, List.of(player)), "a swapped menu is a new screen");

        Object reopened = player.menu;
        player.menu = new Object();
        assertEquals(List.of(), newcomers(tracker, List.of(player)));
        player.menu = reopened;
        assertEquals(List.of(player), newcomers(tracker, List.of(player)), "leaving forgets the viewer");
    }

    @Test
    void progressRefreshesOnATimerOnlyWhileViewed() {
        TownViewers tracker = new TownViewers();
        int step = TownViewers.PROGRESS_REFRESH_TICKS;

        assertFalse(tracker.takeProgressRefresh(100, true), "the opening full set is already fresh");
        assertFalse(tracker.takeProgressRefresh(100 + step - 1, true));
        assertTrue(tracker.takeProgressRefresh(100 + step, true));
        assertFalse(tracker.takeProgressRefresh(101 + step, true));
        assertTrue(tracker.takeProgressRefresh(100 + 2 * step, true));

        assertFalse(tracker.takeProgressRefresh(1000, false));
        assertFalse(tracker.takeProgressRefresh(1001, true), "the timer restarts with the next viewer");
        assertTrue(tracker.takeProgressRefresh(1001 + step, true));
    }
}
