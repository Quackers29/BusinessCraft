package com.quackers29.businesscraft.core;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ResourceIdTest {

    @Test
    void parse_splitsNamespaceAndPath_andDefaultsToMinecraft() {
        assertEquals(new ResourceId("create", "ingots/zinc"), ResourceId.parse("create:ingots/zinc"));
        assertEquals(new ResourceId("minecraft", "bread"), ResourceId.parse("bread"));
        assertEquals(new ResourceId("minecraft", "bread"), ResourceId.parse(":bread"));
        assertEquals("minecraft:bread", ResourceId.parse("bread").toString());
    }

    @Test
    void invalidText_isRejected() {
        for (String bad : new String[] { "", "minecraft:", "Mine:bread", "minecraft:Bread", "a:b:c", "a/b:c",
                "with space" }) {
            assertThrows(IllegalArgumentException.class, () -> ResourceId.parse(bad), bad);
            assertNull(ResourceId.tryParse(bad), bad);
        }
        assertNull(ResourceId.tryParse(null));
    }

    /** Ids must stay interchangeable with resource locations at the Minecraft boundary. */
    @Test
    void acceptsAndRejectsTheSameTextAsResourceLocation() {
        for (String text : new String[] { "bread", ":bread", "mod.x-y_z:a/b.c-d_e", "a:b:c", "A:b", "a:B", "a/b:c" }) {
            ResourceLocation location = ResourceLocation.tryParse(text);
            ResourceId id = ResourceId.tryParse(text);
            assertEquals(location == null ? null : location.toString(), id == null ? null : id.toString(), text);
        }
    }

    @Test
    void sortsByPathThenNamespace() {
        List<ResourceId> ids = new ArrayList<>(List.of(ResourceId.parse("b:apple"), ResourceId.parse("a:bread"),
                ResourceId.parse("a:apple")));
        Collections.sort(ids);
        assertEquals(List.of(ResourceId.parse("a:apple"), ResourceId.parse("b:apple"), ResourceId.parse("a:bread")),
                ids);
    }
}
