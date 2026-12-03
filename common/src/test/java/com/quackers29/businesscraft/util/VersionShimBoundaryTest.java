package com.quackers29.businesscraft.util;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Keeps version-sensitive calls inside {@link BCIds} and {@link ItemStackTags}. */
class VersionShimBoundaryTest {

    private static final Set<String> SHIMS = Set.of("BCIds.java", "ItemStackTags.java");

    private static final Pattern DIRECT_CALL = Pattern.compile(
            "new\\s+(?:net\\.minecraft\\.resources\\.)?ResourceLocation\\s*\\("
                    + "|\\bResourceLocation\\.tryParse\\s*\\("
                    + "|\\.(?:getTag|getOrCreateTag|hasTag|setTag|getOrCreateTagElement|getTagElement"
                    + "|addTagElement|removeTagKey)\\s*\\("
                    + "|\\bItemStack\\.(?:of|isSameItemSameTags)\\b");

    @Test
    void commonMainSourcesGoThroughTheShims() throws IOException {
        Path root = Path.of("src", "main", "java");
        assertTrue(Files.isDirectory(root), "expected to run from the common project directory");

        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                if (SHIMS.contains(file.getFileName().toString())) {
                    continue;
                }
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    if (DIRECT_CALL.matcher(lines.get(i)).find()) {
                        offenders.add(file + ":" + (i + 1) + " " + lines.get(i).trim());
                    }
                }
            }
        }
        assertEquals(List.of(), offenders, "use BCIds / ItemStackTags instead");
    }
}
