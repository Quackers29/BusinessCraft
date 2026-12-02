package com.quackers29.businesscraft.town;

import com.quackers29.businesscraft.data.TownSavedData;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/** The overworld-anchored contract board must find towns that stand in other dimensions. */
class TownLookupAcrossLevelsTest {
    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void findsATownHeldByALaterLevel(@TempDir Path dir) {
        try (ProductionTestEnv env = ProductionTestEnv.install(dir)) {
            TownManager overworld = new TownManager(TownSavedData.create());
            TownManager nether = new TownManager(TownSavedData.create());
            Town town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Nether Town");
            nether.getSavedData().getTowns().put(town.getId(), town);

            List<TownManager> levels = List.of(overworld, nether);
            assertSame(town, TownManager.findTown(levels, Function.identity(), town.getId()));
            assertNull(TownManager.findTown(levels, Function.identity(), UUID.randomUUID()));
            assertNull(TownManager.findTown(levels, Function.identity(), null));
        }
    }
}
