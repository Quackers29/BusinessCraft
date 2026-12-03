package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.RegistryHelper;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.RegistryFields;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MarketViewModelBuilderTest {
    private RegistryHelper savedRegistry;
    private Map<String, ResourceType> savedResources;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedRegistry = PlatformAccess.registry;
        savedResources = RegistryFields.get(ResourceRegistry.class, "RESOURCES");
        // Only id lookups are allowed: walking the whole item registry fails the test
        PlatformAccess.registry = (RegistryHelper) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { RegistryHelper.class }, (proxy, method, args) -> switch (method.getName()) {
                    case "getItem" -> BuiltInRegistries.ITEM.getOptional((ResourceLocation) args[0]).orElse(null);
                    case "getItemKey" -> BuiltInRegistries.ITEM.getKey((Item) args[0]);
                    default -> throw new AssertionError("unexpected registry call " + method.getName());
                });
        ResourceType wood = new ResourceType("wood", ResourceId.parse("minecraft:oak_log"));
        wood.getEquivalents().put(ResourceId.parse("minecraft:oak_log"), 1.0f);
        wood.getEquivalents().put(ResourceId.parse("minecraft:birch_log"), 1.0f);
        wood.getEquivalents().put(ResourceId.parse("missing:log"), 1.0f);
        RegistryFields.set(ResourceRegistry.class, "RESOURCES", Map.of("wood", wood));
    }

    @AfterEach
    void tearDown() {
        PlatformAccess.registry = savedRegistry;
        RegistryFields.set(ResourceRegistry.class, "RESOURCES", savedResources);
    }

    @Test
    void containsOnlyResourceMappedItems() {
        assertEquals(Set.of(McIds.id(Items.OAK_LOG), McIds.id(Items.BIRCH_LOG)),
                MarketViewModelBuilder.buildMarketViewModel().getItemPrices().keySet());
    }

    @Test
    void anItemWithNoMarketPriceFallsBackToOneEmerald() {
        GlobalMarket.get().reset();
        MarketViewModel vm = MarketViewModelBuilder.buildMarketViewModel();

        MarketViewModel.MarketPriceInfo oak = vm.getPriceInfo(McIds.id(Items.OAK_LOG));
        assertEquals(1.0f, oak.getPriceValue());
        assertEquals("1.0 emerald", oak.getPriceDisplay());
        assertFalse(oak.hasKnownPrice());
        assertEquals("Inactive", vm.getMarketStatus());
        assertEquals(0, vm.getTotalPricedItems());
    }
}
