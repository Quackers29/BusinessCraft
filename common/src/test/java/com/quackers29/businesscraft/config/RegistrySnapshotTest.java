package com.quackers29.businesscraft.config;

import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.world.BiomeRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** A hot reload must never clear or refill a collection another thread may be reading. */
class RegistrySnapshotTest {
    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void reloadPublishesNewImmutableSnapshots(@TempDir Path dir) {
        try (ProductionTestEnv env = ProductionTestEnv.install(dir)) {
            env.loadBundledRegistries();
            List<Object> before = snapshots();
            List<Integer> sizes = before.stream().map(RegistrySnapshotTest::size).toList();

            env.loadBundledRegistries();
            List<Object> after = snapshots();

            for (int i = 0; i < before.size(); i++) {
                assertNotSame(before.get(i), after.get(i));
                assertFalse(sizes.get(i) == 0, "bundled data loads");
                assertEquals(sizes.get(i), size(before.get(i)), "old snapshot untouched");
                Object snapshot = after.get(i);
                if (snapshot instanceof Map<?, ?> map) {
                    assertThrows(UnsupportedOperationException.class, map::clear);
                } else {
                    assertThrows(UnsupportedOperationException.class, ((List<?>) snapshot)::clear);
                }
            }
        }
    }

    private static int size(Object snapshot) {
        return snapshot instanceof Map<?, ?> map ? map.size() : ((List<?>) snapshot).size();
    }

    private static List<Object> snapshots() {
        List<Object> found = new ArrayList<>();
        found.add(RegistryFields.get(ResourceRegistry.class, "RESOURCES"));
        found.add(RegistryFields.get(ProductionRegistry.class, "RECIPES"));
        found.add(RegistryFields.get(ProductionRegistry.class, "ESTIMATED_VALUES"));
        found.add(RegistryFields.get(ProductionRegistry.class, "EFFORT_VALUES"));
        found.add(RegistryFields.get(UpgradeRegistry.class, "NODES"));
        found.add(RegistryFields.get(BiomeRegistry.class, "GEN_KITS"));
        found.add(RegistryFields.get(BiomeRegistry.class, "TAG_KITS"));
        found.add(RegistryFields.get(BiomeRegistry.class, "GLOBAL_KITS"));
        return found;
    }
}
