package com.quackers29.businesscraft.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Every hover hint the code asks for has a line in en_us.json, and no extra lines are left over. */
class ItemHintsTest {

    private static JsonObject lang() throws Exception {
        try (InputStream in = ItemHintsTest.class.getResourceAsStream("/assets/businesscraft/lang/en_us.json")) {
            assertNotNull(in, "en_us.json on the test classpath");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void keyFormat() {
        assertEquals("tooltip.businesscraft.town_interface.1", ItemHints.key("town_interface", 1));
    }

    @Test
    void everyHintLineIsTranslatedAndNoneAreLeftOver() throws Exception {
        JsonObject lang = lang();
        Map<String, Integer> hints = Map.of(
                "town_interface", ItemHints.TOWN_INTERFACE_LINES,
                "platform_interface", ItemHints.PLATFORM_INTERFACE_LINES,
                "conductor_clipboard", ItemHints.CONDUCTOR_CLIPBOARD_LINES);
        for (Map.Entry<String, Integer> hint : hints.entrySet()) {
            for (int line = 1; line <= hint.getValue(); line++) {
                String key = ItemHints.key(hint.getKey(), line);
                assertTrue(lang.has(key), "missing " + key);
                assertFalse(lang.get(key).getAsString().isBlank(), "blank " + key);
            }
            String extra = ItemHints.key(hint.getKey(), hint.getValue() + 1);
            assertFalse(lang.has(extra), "unused " + extra);
        }
    }
}
