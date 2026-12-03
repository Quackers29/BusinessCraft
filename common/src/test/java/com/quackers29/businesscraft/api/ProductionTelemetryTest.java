package com.quackers29.businesscraft.api;

import com.quackers29.businesscraft.debug.production.ProductionTelemetryDevHooks;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

/** MA.20: production telemetry is a dev-only implementation behind a no-op hook. */
class ProductionTelemetryTest {

    @Test
    void withoutARegisteredImplementationTheHooksDoNothing() throws IOException {
        try (URLClassLoader empty = new URLClassLoader(new URL[0], null)) {
            ProductionTelemetry hooks = ProductionTelemetry.Holder.load(empty);

            assertSame(ProductionTelemetry.NO_OP, hooks);
            hooks.setGameTick(1);
            hooks.onServerStarted(Path.of("unused"));
            hooks.townCreated(null);
            hooks.onServerStopping();
        }
    }

    @Test
    void devAndTestClasspathsRegisterTheRealTelemetry() {
        assertInstanceOf(ProductionTelemetryDevHooks.class, ProductionTelemetry.get());
    }

    /** Release JARs are built from the main sources, so none of them may hold or name the telemetry. */
    @Test
    void releaseSourcesNeverReferenceTheTelemetryPackage() throws IOException {
        Path root = Path.of("").toAbsolutePath().getParent();
        for (String module : List.of("common", "forge", "fabric")) {
            Path main = root.resolve(module).resolve("src/main");
            assertFalse(Files.exists(main.resolve("java/com/quackers29/businesscraft/debug/production")));
            try (Stream<Path> files = Files.walk(main)) {
                List<Path> offenders = files.filter(file -> file.toString().endsWith(".java"))
                        .filter(file -> read(file).contains("debug.production."))
                        .toList();
                assertEquals(List.of(), offenders);
            }
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
