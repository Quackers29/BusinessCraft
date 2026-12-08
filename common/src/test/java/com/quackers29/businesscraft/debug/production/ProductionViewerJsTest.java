package com.quackers29.businesscraft.debug.production;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Runs the production viewer's JavaScript unit tests ({@code src/test/js}) with Node when it is installed;
 * skipped otherwise, since the mod itself never needs Node.
 */
class ProductionViewerJsTest {
    private static final Path TESTS = Path.of("src", "test", "js", "production-viewer.test.js");

    @Test
    void theViewerModulesPassTheirNodeTests() throws Exception {
        assertTrue(Files.exists(TESTS), "missing " + TESTS.toAbsolutePath());
        Optional<String> node = node();
        assumeTrue(node.isPresent(), "node is not installed");
        Process process = new ProcessBuilder(node.get(), "--test", TESTS.toString()).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), "node tests timed out");
        assertEquals(0, process.exitValue(), output);
    }

    /** node on the PATH, or the newest one nvm installed. */
    static Optional<String> node() throws IOException {
        for (String dir : System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)) {
            for (String name : List.of("node", "node.exe")) {
                Path candidate = Path.of(dir, name);
                if (Files.isExecutable(candidate)) {
                    return Optional.of(candidate.toString());
                }
            }
        }
        Path nvm = Path.of(System.getProperty("user.home"), ".nvm", "versions", "node");
        if (Files.isDirectory(nvm)) {
            List<Path> versions = new ArrayList<>();
            try (var stream = Files.list(nvm)) {
                stream.forEach(versions::add);
            }
            versions.sort(null);
            for (int i = versions.size() - 1; i >= 0; i--) {
                Path candidate = versions.get(i).resolve("bin").resolve("node");
                if (Files.isExecutable(candidate)) {
                    return Optional.of(candidate.toString());
                }
            }
        }
        return Optional.empty();
    }
}
