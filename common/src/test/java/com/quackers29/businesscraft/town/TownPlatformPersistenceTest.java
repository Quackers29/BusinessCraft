package com.quackers29.businesscraft.town;

import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.mc.McCoords;
import com.quackers29.businesscraft.data.TownSavedData;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** MA.1: the town save is the single source of truth for platforms and their learned routes. */
class TownPlatformPersistenceTest {
    private static final UUID TOWN = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID DEST = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final BlockPos INTERFACE = new BlockPos(6, 64, 0);

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void platformsAndLearnedRoutesSurviveTheTownSave() {
        TownSavedData data = TownSavedData.create();
        Town town = new Town(TOWN, new BlockPos(0, 64, 0), "Alpha");
        data.putTown(town);
        UUID id = town.getPlatformManager().addInterfacePlatform(INTERFACE);
        Platform platform = town.getPlatformManager().getPlatform(id);
        platform.setStartPos(McCoords.coord(new BlockPos(6, 64, 2)));
        platform.setEndPos(McCoords.coord(new BlockPos(6, 64, 8)));
        platform.enableDestination(DEST);
        platform.setDestinationMode(DestinationMode.AUTO);
        platform.getLearnedRoutes().recordSuccess(DEST, 100, 2.0, 400, 12, 0.05);

        TownSavedData loadedData = TownSavedData.load(data.save(new CompoundTag()));
        Town loaded = loadedData.getTowns().get(TOWN);
        Platform again = loaded.getPlatformManager().getPlatform(id);

        assertEquals(platform, again);
        assertEquals(McCoords.coord(INTERFACE), again.getInterfacePos());
        assertEquals(Set.of(DEST), again.getEnabledDestinations());
        assertTrue(again.getLearnedRoutes().snapshotEntries().containsKey(DEST));
        assertEquals(0, loaded.getRevision(), "loading is not a change");
    }

    @Test
    void everyPlatformChangeFlagsTheTownSave() {
        TownSavedData data = TownSavedData.create();
        Town town = new Town(TOWN, new BlockPos(0, 64, 0), "Alpha");
        data.putTown(town);
        UUID id = town.getPlatformManager().addInterfacePlatform(INTERFACE);
        Platform platform = town.getPlatformManager().getPlatform(id);

        assertFlags(data, town, () -> platform.setEnabled(false));
        assertFlags(data, town, () -> platform.setName("North Gate"));
        assertFlags(data, town, () -> platform.setStartPos(McCoords.coord(new BlockPos(6, 64, 2))));
        assertFlags(data, town, () -> platform.setEndPos(McCoords.coord(new BlockPos(6, 64, 8))));
        assertFlags(data, town, () -> platform.setSearchRadius(25));
        assertFlags(data, town, () -> platform.setSpread(5));
        assertFlags(data, town, () -> platform.setDestinationMode(DestinationMode.ANY));
        assertFlags(data, town, () -> platform.setDestinationEnabled(DEST, true));
        assertFlags(data, town, () -> platform.setDestinationEnabled(DEST, false));
        assertFlags(data, town, () -> platform.getLearnedRoutes().recordSuccess(DEST, 100, 2.0, 400, 12, 0.05));
        assertFlags(data, town, platform::clearLearnedRoutes);
        assertFlags(data, town, () -> town.getPlatformManager().removePlatform(id));
    }

    @Test
    void aLoadedPlatformStillFlagsItsTown() {
        Town town = new Town(TOWN, new BlockPos(0, 64, 0), "Alpha");
        UUID id = town.getPlatformManager().addInterfacePlatform(INTERFACE);
        CompoundTag tag = new CompoundTag();
        TownCodec.write(town, tag);

        TownSavedData data = TownSavedData.create();
        Town loaded = TownCodec.read(tag);
        data.putTown(loaded);

        assertFlags(data, loaded, () -> loaded.getPlatformManager().getPlatform(id).setEnabled(false));
    }

    @Test
    void settingAnUnchangedValueDoesNotFlagTheTown() {
        Town town = new Town(TOWN, new BlockPos(0, 64, 0), "Alpha");
        UUID id = town.getPlatformManager().addInterfacePlatform(INTERFACE);
        Platform platform = town.getPlatformManager().getPlatform(id);
        int revision = town.getRevision();

        platform.setEnabled(platform.isEnabled());
        platform.setSearchRadius(platform.getSearchRadius());
        platform.setDestinationMode(platform.getDestinationMode());
        platform.disableDestination(DEST);

        assertEquals(revision, town.getRevision());
    }

    private static void assertFlags(TownSavedData data, Town town, Runnable change) {
        data.setDirty(false);
        int revision = town.getRevision();
        int platformRevision = town.getPlatformManager().getRevision();
        change.run();
        assertTrue(data.isDirty());
        assertTrue(town.getRevision() > revision);
        assertTrue(town.getPlatformManager().getRevision() > platformRevision);
    }
}
