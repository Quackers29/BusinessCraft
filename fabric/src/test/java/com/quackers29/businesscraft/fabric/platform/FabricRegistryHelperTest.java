package com.quackers29.businesscraft.fabric.platform;

import com.quackers29.businesscraft.fabric.FabricTestBootstrap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class FabricRegistryHelperTest {
    private final FabricRegistryHelper helper = new FabricRegistryHelper();

    @BeforeAll
    static void boot() {
        FabricTestBootstrap.init();
    }

    @Test
    void itemLookupsGoBothWaysAndUnknownIdsAreNull() {
        assertEquals(Items.BREAD, helper.getItem(new ResourceLocation("minecraft:bread")));
        assertEquals(new ResourceLocation("minecraft:bread"), helper.getItemKey(Items.BREAD));
        assertNull(helper.getItem(new ResourceLocation("businesscraft:no_such_item")));
    }
}
