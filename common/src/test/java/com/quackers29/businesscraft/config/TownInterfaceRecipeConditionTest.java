package com.quackers29.businesscraft.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownInterfaceRecipeConditionTest {
    private static final String ID = "businesscraft:craftable_town_interface";

    @Test
    void theRecipeIsGatedForBothLoaders() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/data/businesscraft/recipes/town_interface.json");
                Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            JsonObject recipe = JsonParser.parseReader(reader).getAsJsonObject();
            assertEquals(ID, recipe.getAsJsonArray("conditions").get(0).getAsJsonObject().get("type").getAsString());
            assertEquals(ID, recipe.getAsJsonArray("fabric:load_conditions").get(0).getAsJsonObject()
                    .get("condition").getAsString());
        }
        assertEquals(ID, TownInterfaceRecipeCondition.NAMESPACE + ":" + TownInterfaceRecipeCondition.PATH);
    }

    @Test
    void theConditionFollowsTheConfig() {
        boolean saved = GeneralConfig.get().craftableTownInterface;
        try {
            GeneralConfig.get().craftableTownInterface = false;
            assertFalse(TownInterfaceRecipeCondition.test());
            GeneralConfig.get().craftableTownInterface = true;
            assertTrue(TownInterfaceRecipeCondition.test());
        } finally {
            GeneralConfig.get().craftableTownInterface = saved;
        }
    }
}
