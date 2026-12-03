package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.api.ITownDataProvider;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.RegistryHelper;
import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-033: Client Data Synchronization (Test + Docs Loop).
 *
 * Covers ClientSyncHelper resource tag roundtrips using registry keys, and cache clearing.
 */
class ClientSyncHelperTest {

    private ClientSyncHelper helper;
    private RegistryHelper savedRegistry;

    private static final UUID TOWN_A = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private static final UUID PLAYER_1 = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() throws Exception {
        helper = new ClientSyncHelper();

        savedRegistry = PlatformAccess.registry;
        PlatformAccess.registry = new TestRegistryHelper();
    }

    @AfterEach
    void tearDown() {
        PlatformAccess.registry = savedRegistry;
        // fresh helper each test; no static maps to restore
    }

    // --- test doubles ---

    private static class TestRegistryHelper implements RegistryHelper {
        @Override
        @SuppressWarnings("unchecked")
        public <T extends net.minecraft.world.level.block.Block> java.util.function.Supplier<T> registerBlock(String name, java.util.function.Supplier<T> block) {
            return () -> null;
        }
        @Override
        @SuppressWarnings("unchecked")
        public <T extends net.minecraft.world.item.Item> java.util.function.Supplier<T> registerBlockItem(String name, java.util.function.Supplier<? extends net.minecraft.world.level.block.Block> block) {
            return () -> null;
        }
        @Override
        @SuppressWarnings("unchecked")
        public <T extends net.minecraft.world.entity.EntityType<?>> java.util.function.Supplier<T> registerEntityType(String name, java.util.function.Supplier<T> entityType) {
            return () -> null;
        }
        @Override
        @SuppressWarnings("unchecked")
        public <T extends net.minecraft.world.level.block.entity.BlockEntityType<?>> java.util.function.Supplier<T> registerBlockEntityType(String name, java.util.function.Supplier<T> blockEntityType) {
            return () -> null;
        }
        @Override
        @SuppressWarnings("unchecked")
        public <T extends net.minecraft.world.inventory.MenuType<?>> java.util.function.Supplier<T> registerMenuType(String name, java.util.function.Supplier<T> menuType) {
            return () -> null;
        }
        @Override
        @SuppressWarnings("unchecked")
        public <T extends net.minecraft.world.inventory.AbstractContainerMenu> java.util.function.Supplier<net.minecraft.world.inventory.MenuType<T>> registerExtendedMenuType(String name, MenuFactory<T> factory) {
            return () -> null;
        }

        @Override
        public Item getItem(ResourceLocation location) {
            if (location == null) return null;
            return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(location);
        }

        @Override
        public ResourceLocation getItemKey(Item item) {
            if (item == null) return null;
            return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        }

        @Override
        public Iterable<Item> getItems() {
            return net.minecraft.core.registries.BuiltInRegistries.ITEM;
        }
    }

    /**
     * Minimal ITownDataProvider double. Only the methods exercised by ClientSyncHelper
     * (getAllResources) return interesting
     * values; everything else is safe no-op / empty / zero.
     */
    private static class TestProvider implements ITownDataProvider {
        private final Map<Item, Long> resources;
        private final Map<Item, Long> communal;
        private final List<VisitHistoryRecord> visits;

        TestProvider(Map<Item, Long> resources, Map<Item, Long> communal, List<VisitHistoryRecord> visits) {
            this.resources = resources != null ? resources : Collections.emptyMap();
            this.communal = communal != null ? communal : Collections.emptyMap();
            this.visits = visits != null ? visits : Collections.emptyList();
        }

        @Override public UUID getTownId() { return null; }
        @Override public String getTownName() { return ""; }
        @Override public void addResource(Item item, long count) {}
        @Override public long getResourceCount(Item item) { return 0; }
        @Override public Map<Item, Long> getAllResources() { return resources; }
        @Override public boolean addToCommunalStorage(Item item, long count) { return false; }
        @Override public long getCommunalStorageCount(Item item) { return 0; }
        @Override public Map<Item, Long> getAllCommunalStorageItems() { return communal; }
        @Override public boolean addToPersonalStorage(UUID playerId, Item item, long count) { return false; }
        @Override public long getPersonalStorageCount(UUID playerId, Item item) { return 0; }
        @Override public Map<Item, Long> getPersonalStorageItems(UUID playerId) { return Collections.emptyMap(); }
        @Override public long getPopulation() { return 0; }
        @Override public long getTouristCount() { return 0; }
        @Override public long getMaxTourists() { return 0; }
        @Override public boolean canAddMoreTourists() { return false; }
        @Override public long getWorkUnits() { return 0; }
        @Override public long getWorkUnitCap() { return 0; }
        @Override public boolean isTouristSpawningEnabled() { return false; }
        @Override public void setTouristSpawningEnabled(boolean enabled) {}
        @Override public boolean canSpawnTourists() { return false; }
        @Override public void markDirty() {}
        @Override public BlockPos getPosition() { return BlockPos.ZERO; }
        @Override public void addVisitor(UUID fromTownId) {}
        @Override public int getTotalVisitors() { return 0; }
        @Override public void recordVisit(UUID originTownId, int count, BlockPos originPos) {}
        @Override public List<VisitHistoryRecord> getVisitHistory() { return visits; }
    }

    // --- resource tag roundtrip (uses registry double) ---

    @Test
    void resourceSyncRoundtrip_singleItem_writesAndReadsViaRegistryKey() {
        Map<Item, Long> res = new HashMap<>();
        res.put(Items.IRON_INGOT, 42L);
        ITownDataProvider provider = new TestProvider(res, Collections.emptyMap(), Collections.emptyList());

        CompoundTag tag = new CompoundTag();
        helper.syncResourcesForClient(tag, provider);

        // Now load into a fresh helper (different instance to prove roundtrip)
        ClientSyncHelper reader = new ClientSyncHelper();
        // ensure it also sees the test registry
        // (PlatformAccess is static, still our double from @BeforeEach)
        reader.loadResourcesFromTag(tag);

        Map<Item, Long> loaded = reader.getClientResources();
        assertEquals(42L, loaded.get(Items.IRON_INGOT));
        // Hand-computed: the key written is BuiltInRegistries.ITEM.getKey(IRON_INGOT).toString()
        // which after McBootstrap is "minecraft:iron_ingot"; load parses it back to the same Item.
    }

    @Test
    void loadResourcesFromTag_withoutClientResourcesKey_doesNotClear() {
        // Seed state: sync writes the tag, *load* actually populates this helper's cache
        Map<Item, Long> seed = new HashMap<>();
        seed.put(Items.COAL, 7L);
        ITownDataProvider p = new TestProvider(seed, Collections.emptyMap(), Collections.emptyList());
        CompoundTag tag1 = new CompoundTag();
        helper.syncResourcesForClient(tag1, p);
        helper.loadResourcesFromTag(tag1); // now helper has COAL=7

        // Load a tag that has NO "clientResources" subtag
        CompoundTag emptyish = new CompoundTag();
        emptyish.put("unrelated", new CompoundTag());
        helper.loadResourcesFromTag(emptyish);

        // Original seeded value should still be there (no clear happened per the "if (contains)" guard)
        assertEquals(7L, helper.getClientResources().get(Items.COAL));
    }

    @Test
    void clearAll_emptiesResourceEscrowAndWantedCaches() {
        CompoundTag tag = new CompoundTag();
        CompoundTag amounts = new CompoundTag();
        amounts.putLong("minecraft:coal", 3L);
        tag.put("clientResources", amounts);
        tag.put("clientEscrowedResources", amounts.copy());
        tag.put("clientWantedResources", amounts.copy());
        helper.loadResourcesFromTag(tag);
        helper.loadEscrowedResourcesFromTag(tag);
        helper.loadWantedResourcesFromTag(tag);
        assertEquals(3L, helper.getClientWantedResources().get(Items.COAL));

        helper.clearAll();

        assertTrue(helper.getClientResources().isEmpty());
        assertTrue(helper.getClientEscrowedResources().isEmpty());
        assertTrue(helper.getClientWantedResources().isEmpty());
    }
}
