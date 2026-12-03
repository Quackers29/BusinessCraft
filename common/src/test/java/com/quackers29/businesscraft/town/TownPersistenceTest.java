package com.quackers29.businesscraft.town;

import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.RegistryHelper;
import com.quackers29.businesscraft.data.TownSavedData;
import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownPersistenceTest {
    private static final UUID TOWN_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final BlockPos POS = new BlockPos(3, 64, 9);

    private RegistryHelper savedRegistry;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedRegistry = PlatformAccess.registry;
        PlatformAccess.registry = new ItemRegistry();
        TownManager.clearInstances();
    }

    @AfterEach
    void tearDown() {
        PlatformAccess.registry = savedRegistry;
        TownManager.clearInstances();
    }

    @Test
    void saveLoad_roundTripsEscrowedResources() {
        Town town = new Town(TOWN_ID, POS, "Escrow");
        town.addEscrowResource("minecraft:diamond", 4);

        CompoundTag tag = new CompoundTag();
        TownCodec.write(town, tag);
        assertTrue(tag.contains("escrowedResources"));
        assertFalse(tag.contains("escrow"));

        Town loaded = TownCodec.read(tag);
        assertEquals(4L, loaded.getEscrowResourceCount("minecraft:diamond"));
    }

    @Test
    void saveLoad_roundTripsHappiness() {
        Town town = new Town(TOWN_ID, POS, "Happy");
        town.setHappiness(72.5f);

        CompoundTag tag = new CompoundTag();
        TownCodec.write(town, tag);
        Town loaded = TownCodec.read(tag);
        assertEquals(72.5f, loaded.getHappiness(), 0.001f);
    }

    @Test
    void addResource_marksSavedDataDirty() {
        Town town = new Town(TOWN_ID, POS, "Dirty");
        TownSavedData data = TownSavedData.create();
        data.putTown(town);
        TownManager manager = new TownManager(data);
        TownManager.installForTest(manager);
        data.setDirty(false);

        town.addResource("food", 3);

        assertTrue(data.isDirty());
        assertEquals(3L, town.getResourceCount("food"));
    }

    @Test
    void save_omitsTownSearchRadius_andLoadIgnoresALeftoverKey() {
        Town town = new Town(TOWN_ID, POS, "NoRadius");
        CompoundTag saved = new CompoundTag();
        TownCodec.write(town, saved);
        assertFalse(saved.contains("searchRadius"));

        CompoundTag legacy = new CompoundTag();
        legacy.putUUID("id", TOWN_ID);
        legacy.putString("name", "LegacyRadius");
        legacy.putInt("posX", POS.getX());
        legacy.putInt("posY", POS.getY());
        legacy.putInt("posZ", POS.getZ());
        legacy.putInt("searchRadius", 33);
        Town loaded = TownCodec.read(legacy);
        assertEquals("LegacyRadius", loaded.getName());
        assertEquals(POS, loaded.getPosition());
    }

    /** Every persisted part of a town survives the codec: writing the loaded town gives the same tag. */
    @Test
    void codecRoundTripsEveryPartOfATown() {
        UUID visitor = UUID.fromString("55555555-5555-5555-5555-555555555555");
        Town town = new Town(TOWN_ID, POS, "Full");
        town.setHappiness(61f);
        town.setWorkUnits(12);
        town.setTouristCount(3);
        town.addResource("food", 7);
        town.depositUnits("iron", 2.5);
        town.addEscrowResource("wood", 4);
        town.recordVisit(visitor, 2, new BlockPos(40, 64, -8));
        town.getUpgrades().addFlatModifier("storage_cap_all", 50f);
        town.getContracts().restoreLastContractCheckTime(1234L);
        town.getProduction().restore(java.util.Map.of("farm", 0.25f), java.util.Map.of("out:food", 0.5));
        town.getUpgrades().restore(java.util.Map.of("basic", 2), "next", 1.5f, 0,
                new java.util.HashMap<>(town.getUpgrades().getFlatModifiers()));
        UUID platform = town.getPlatformManager().addInterfacePlatform(new BlockPos(9, 64, 9));
        town.getPlatformManager().setPlatformPathStart(platform, new BlockPos(9, 64, 11));

        CompoundTag written = TownCodec.write(town);
        Town loaded = TownCodec.read(written);

        assertEquals(written, TownCodec.write(loaded));
        assertEquals(7L, loaded.getResourceCount("food"));
        assertEquals(2L, loaded.getResourceCount("iron"));
        assertEquals(4L, loaded.getEscrowResourceCount("wood"));
        assertEquals(12L, loaded.getWorkUnits());
        assertEquals(2, loaded.getUpgrades().getUpgradeLevels().get("basic"));
        assertEquals("next", loaded.getUpgrades().getCurrentResearchNode());
        assertEquals(1234L, loaded.getContracts().getLastContractCheckTime());
        assertEquals(0.25f, loaded.getProduction().getRecipeProgress().get("farm"));
        assertEquals(1, loaded.getVisitHistory().size());
        assertEquals(new BlockPos(40, 64, -8), loaded.getVisitHistory().get(0).getOriginPos());
        assertEquals(new com.quackers29.businesscraft.core.BlockCoord(9, 64, 11),
                loaded.getPlatformManager().getPlatform(platform).getStartPos());
    }

    private static final class ItemRegistry implements RegistryHelper {
        @Override
        public <T extends net.minecraft.world.level.block.Block> java.util.function.Supplier<T> registerBlock(
                String name, java.util.function.Supplier<T> block) {
            return () -> null;
        }

        @Override
        public <T extends Item> java.util.function.Supplier<T> registerBlockItem(String name,
                java.util.function.Supplier<? extends net.minecraft.world.level.block.Block> block) {
            return () -> null;
        }

        @Override
        public <T extends net.minecraft.world.entity.EntityType<?>> java.util.function.Supplier<T> registerEntityType(
                String name, java.util.function.Supplier<T> entityType) {
            return () -> null;
        }

        @Override
        public <T extends net.minecraft.world.level.block.entity.BlockEntityType<?>> java.util.function.Supplier<T> registerBlockEntityType(
                String name, java.util.function.Supplier<T> blockEntityType) {
            return () -> null;
        }

        @Override
        public <T extends net.minecraft.world.inventory.MenuType<?>> java.util.function.Supplier<T> registerMenuType(
                String name, java.util.function.Supplier<T> menuType) {
            return () -> null;
        }

        @Override
        public <T extends net.minecraft.world.inventory.AbstractContainerMenu> java.util.function.Supplier<net.minecraft.world.inventory.MenuType<T>> registerExtendedMenuType(
                String name, MenuFactory<T> factory) {
            return () -> null;
        }

        @Override
        public Item getItem(ResourceLocation location) {
            return location == null ? null : BuiltInRegistries.ITEM.get(location);
        }

        @Override
        public ResourceLocation getItemKey(Item item) {
            return item == null ? null : BuiltInRegistries.ITEM.getKey(item);
        }

        @Override
        public Iterable<Item> getItems() {
            return java.util.List.of();
        }
    }
}
