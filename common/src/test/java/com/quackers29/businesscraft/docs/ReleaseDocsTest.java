package com.quackers29.businesscraft.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/** The release texts stay in step across loaders and keep the warnings players need. */
class ReleaseDocsTest {
    private static final Path REPO = Path.of("..");

    private static String read(String file) throws IOException {
        return Files.readString(REPO.resolve(file));
    }

    private static String match(String text, String regex) {
        Matcher matcher = Pattern.compile(regex, Pattern.DOTALL).matcher(text);
        assertTrue(matcher.find(), regex);
        return matcher.group(1).strip();
    }

    @Test
    void bothLoadersShipTheSameModDescription() throws IOException {
        String forge = match(read("forge/src/main/resources/META-INF/mods.toml"), "description='''(.*?)'''");
        String fabric = match(read("fabric/src/main/resources/fabric.mod.json"), "\"description\": \"(.*?)\"");

        assertEquals(forge, fabric);
    }

    @Test
    void readmeAndListingsCarryTheBetaWarnings() throws IOException {
        for (String file : List.of("README.md", "docs/listings/modrinth.md", "docs/listings/curseforge.md")) {
            String text = read(file);
            for (String required : List.of("Tourists do not walk", "1.20.1",
                    "productions.csv", "upgrades.csv", "items.csv",
                    "https://github.com/Quackers29/BusinessCraft/issues")) {
                assertTrue(text.contains(required), file + " is missing: " + required);
            }
        }
    }

    @Test
    void readmeLinksPointAtExistingFiles() throws IOException {
        Matcher link = Pattern.compile("\\]\\((?!https?:)([^)#]+)\\)").matcher(read("README.md"));
        while (link.find()) {
            Path target = REPO.resolve(link.group(1).replace("%20", " "));
            assertTrue(Files.exists(target), "README.md links to a missing file: " + link.group(1));
        }
    }
}
