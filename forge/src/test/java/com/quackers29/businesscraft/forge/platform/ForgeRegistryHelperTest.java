package com.quackers29.businesscraft.forge.platform;

import com.quackers29.businesscraft.forge.ForgeBootstrap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.RegistryObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ForgeRegistryHelperTest {
    private final ForgeRegistryHelper helper = new ForgeRegistryHelper();

    @BeforeAll
    static void boot() {
        ForgeBootstrap.init();
    }

    @Test
    void unknownItemIdsResolveToNullRatherThanAir() {
        assertEquals(Items.BREAD, helper.getItem(new ResourceLocation("minecraft:bread")));
        assertNull(helper.getItem(new ResourceLocation("businesscraft:no_such_item")));
    }

    @Test
    void registrationIsDeferredUnderTheModNamespace() {
        Supplier<Item> deferred = helper.registerItem("forge_test_item", () -> new Item(new Item.Properties()));

        assertEquals(1, ForgeRegistryHelper.ITEMS.getEntries().stream()
                .map(RegistryObject::getId)
                .filter(new ResourceLocation("businesscraft:forge_test_item")::equals)
                .count());
        assertNull(helper.getItem(new ResourceLocation("businesscraft:forge_test_item")),
                "nothing is registered until Forge fires the event");
    }
}
