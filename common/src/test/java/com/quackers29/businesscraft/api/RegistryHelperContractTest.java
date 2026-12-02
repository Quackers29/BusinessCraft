package com.quackers29.businesscraft.api;

import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class RegistryHelperContractTest {

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void lookupBuiltInItem_knownItem_returnsRegisteredItem() {
        assertSame(Items.EMERALD, RegistryHelper.lookupBuiltInItem(new ResourceLocation("minecraft", "emerald")));
        assertSame(Items.AIR, RegistryHelper.lookupBuiltInItem(new ResourceLocation("minecraft", "air")));
    }

    @Test
    void lookupBuiltInItem_unknownOrNull_returnsNullNeverAir() {
        assertNull(RegistryHelper.lookupBuiltInItem(new ResourceLocation("businesscraft", "nonexistent_test_item")));
        assertNull(RegistryHelper.lookupBuiltInItem(null));
    }
}
