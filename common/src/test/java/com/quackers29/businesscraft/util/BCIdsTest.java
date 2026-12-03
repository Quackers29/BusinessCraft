package com.quackers29.businesscraft.util;

import net.minecraft.ResourceLocationException;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BCIdsTest {

    @Test
    void of_joinsNamespaceAndPath() {
        ResourceLocation id = BCIds.of("businesscraft", "textures/entity/tourist/a.png");
        assertEquals("businesscraft", id.getNamespace());
        assertEquals("textures/entity/tourist/a.png", id.getPath());
    }

    @Test
    void parse_splitsOnColonAndDefaultsToMinecraft() {
        assertEquals("businesscraft:tourist", BCIds.parse("businesscraft:tourist").toString());
        assertEquals("minecraft:oak_log", BCIds.parse("oak_log").toString());
    }

    @Test
    void illegalCharacters_throwFromOfAndParse_butNotTryParse() {
        assertThrows(ResourceLocationException.class, () -> BCIds.of("businesscraft", "Bad Path"));
        assertThrows(ResourceLocationException.class, () -> BCIds.parse("Bad Id"));
        assertNull(BCIds.tryParse("Bad Id"));
    }

    @Test
    void tryParse_acceptsValidIds() {
        assertEquals(BCIds.of("minecraft", "emerald"), BCIds.tryParse("minecraft:emerald"));
    }
}
