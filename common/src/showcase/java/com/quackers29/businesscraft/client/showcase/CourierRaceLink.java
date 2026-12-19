package com.quackers29.businesscraft.client.showcase;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Cue cards between the dedicated server and the two smoke clients, as numbered files in one shared
 * directory. They only say what to press and when. Everything the courier stage proves travels through
 * the game's own packets, and the server judges its own state.
 */
final class CourierRaceLink {
    static final String PROPERTY = "businesscraft.multiplayerSmoke.courierDir";
    static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long POLL_MILLIS = 25;

    private CourierRaceLink() {
    }

    /** @return the shared directory, or null when this run has no courier stage */
    static Path directory() {
        String value = System.getProperty(PROPERTY);
        return value == null || value.isBlank() ? null : Path.of(value);
    }

    static Path cue(Path directory, String player, int number) {
        return directory.resolve(player + "-" + number + ".cue.json");
    }

    static Path reply(Path directory, String player, int number) {
        return directory.resolve(player + "-" + number + ".reply.json");
    }

    /** The reader never sees a half-written file. */
    static void write(Path path, Object body) throws IOException {
        Path part = path.resolveSibling(path.getFileName() + ".part");
        Files.writeString(part, JSON.toJson(body) + "\n");
        Files.move(part, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    static JsonObject await(Path path, long timeoutMillis) throws IOException, InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (!Files.exists(path)) {
            if (System.currentTimeMillis() > deadline) {
                throw new IllegalStateException("no " + path.getFileName() + " after " + timeoutMillis / 1000 + "s");
            }
            Thread.sleep(POLL_MILLIS);
        }
        return JSON.fromJson(Files.readString(path), JsonObject.class);
    }
}
