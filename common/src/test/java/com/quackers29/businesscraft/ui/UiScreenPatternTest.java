package com.quackers29.businesscraft.ui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Holds the screen pattern in docs/UI_STYLE.md: the retained widget tree is frozen. */
class UiScreenPatternTest {
    private static final Path ROOT = Path.of("src/main/java/com/quackers29/businesscraft");
    private static final Pattern RETAINED_IMPORT = Pattern.compile(
            "(?m)^import com\\.quackers29\\.businesscraft\\.ui\\.(components\\.|builders\\.|layout\\.BC)");

    /** Users of the retained widgets outside their own packages. Remove entries as screens move off; never add one. */
    private static final Set<String> FROZEN_USERS = Set.of(
            "ui/modal/core/BCPopupScreen.java",
            "ui/modal/specialized/BCModalGridScreen.java",
            "ui/screens/BaseTownScreen.java",
            "ui/screens/town/TownInterfaceScreen.java",
            "ui/screens/town/TownNamePopup.java",
            "ui/screens/town/TownTabController.java",
            "ui/tabs/BaseTownTab.java",
            "ui/tabs/OverviewTab.java",
            "ui/tabs/ProductionTab.java",
            "ui/tabs/ResourcesTab.java",
            "ui/tabs/SettingsTab.java");

    @Test
    void noNewCodeUsesTheRetainedWidgetTree() throws IOException {
        Set<String> users = new TreeSet<>();
        try (Stream<Path> files = Files.walk(ROOT)) {
            files.filter(path -> path.toString().endsWith(".java")).forEach(path -> {
                String name = ROOT.relativize(path).toString().replace('\\', '/');
                if (name.startsWith("ui/components/") || name.startsWith("ui/builders/")
                        || name.startsWith("ui/layout/")) {
                    return;
                }
                if (RETAINED_IMPORT.matcher(read(path)).find()) {
                    users.add(name);
                }
            });
        }
        assertEquals(new TreeSet<>(FROZEN_USERS), users);
    }

    @Test
    void screenManagersDoNotReturn() {
        assertFalse(Files.exists(ROOT.resolve("ui/managers")));
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
