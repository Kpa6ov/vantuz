package com.he.vantuz.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * One-shot move of state written under the client's pre-rename name.
 *
 * <p>Runs once at client startup, before any config, crosshair, statistics,
 * gallery or updater code resolves the new paths. Every entry is moved only
 * when the old path exists and the new one does not: when both exist, both are
 * left untouched, so a newer file can never be overwritten by stale state.
 * Failures are logged and never propagate; the client starts with defaults or
 * whatever already exists at the new path.</p>
 *
 * <p>The chat room default changed with the rename, so the exact old room value
 * in a just-moved config or profile is rewritten, otherwise migrated users and
 * fresh installs would end up in different public rooms.</p>
 */
public final class LegacyVantuzMigration {
    private static final Logger LOGGER = LoggerFactory.getLogger("vantuz-migration");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final String LEGACY_ROOM = "cheatclient";
    private static final String ROOM = "vantuz";
    private static final String LEGACY_GALLERY = ".cheatclient-gallery-v1";
    private static final String GALLERY = ".vantuz-gallery-v1";
    /** The index is written inside screenshots/; recovery sidecars sit next to it. */
    private static final String[] GALLERY_SUFFIXES = {"", ".bak", ".move", ".lock"};

    private static final String[][] CONFIG_PLAIN_ENTRIES = {
            {"cheatclient-favorites.txt", "vantuz-favorites.txt"},
            {"cheatclient-packets.log", "vantuz-packets.log"},
    };

    private static final String[][] GAME_ENTRIES = {
            {".cheatclient-update", ".vantuz-update"},
    };

    private LegacyVantuzMigration() {}

    /** Called first in {@code onInitializeClient}; resolves the running game's directories. */
    public static void migrate() {
        FabricLoader loader = FabricLoader.getInstance();
        migrate(loader.getConfigDir(), loader.getGameDir());
    }

    /**
     * Moves legacy entries from {@code configDir} and {@code gameDir}.
     *
     * @return how many entries were moved; {@code 0} when there was nothing to move
     */
    public static int migrate(Path configDir, Path gameDir) {
        int moved = 0;

        Path config = configDir.resolve("vantuz.json");
        if (move(configDir.resolve("cheatclient.json"), config)) {
            moved++;
            rewriteChatRoom(config);
        }
        if (move(configDir.resolve("cheatclient"), configDir.resolve("vantuz"))) {
            moved++;
            rewriteProfileChatRooms(configDir.resolve("vantuz").resolve("profiles"));
        }
        moved += moveAll(configDir, CONFIG_PLAIN_ENTRIES);
        moved += moveAll(gameDir, GAME_ENTRIES);

        Path screenshots = gameDir.resolve("screenshots");
        for (String suffix : GALLERY_SUFFIXES) {
            if (move(screenshots.resolve(LEGACY_GALLERY + suffix), screenshots.resolve(GALLERY + suffix))) moved++;
        }

        if (moved > 0) LOGGER.info("Migrated {} legacy state entr{}", moved, moved == 1 ? "y" : "ies");
        return moved;
    }

    private static int moveAll(Path root, String[][] entries) {
        int moved = 0;
        for (String[] entry : entries) {
            if (move(root.resolve(entry[0]), root.resolve(entry[1]))) moved++;
        }
        return moved;
    }

    private static boolean move(Path from, Path to) {
        try {
            // NOFOLLOW_LINKS: a dangling link still occupies its path, so neither side
            // may be treated as free in that case.
            if (!Files.exists(from, LinkOption.NOFOLLOW_LINKS)
                    || Files.exists(to, LinkOption.NOFOLLOW_LINKS)) return false;
            Files.move(from, to);
            LOGGER.info("Migrated legacy state {} -> {}", from.getFileName(), to.getFileName());
            return true;
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not migrate legacy state {} -> {}", from, to, exception);
            return false;
        }
    }

    private static void rewriteProfileChatRooms(Path profiles) {
        if (!Files.isDirectory(profiles, LinkOption.NOFOLLOW_LINKS)) return;
        try (Stream<Path> files = Files.list(profiles)) {
            files.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .forEach(LegacyVantuzMigration::rewriteChatRoom);
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not scan moved legacy profiles for the old chat room: {}", profiles, exception);
        }
    }

    /**
     * Rewrites only the exact old value of {@code modules.ClientChat.settings.Room}
     * and only when it is a string. A file that does not need the change is not
     * rewritten, so its formatting and bytes stay untouched.
     */
    private static void rewriteChatRoom(Path file) {
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file));
            if (!parsed.isJsonObject()) return;
            JsonObject settings = object(object(object(parsed.getAsJsonObject(), "modules"), "ClientChat"), "settings");
            if (settings == null) return;
            JsonElement room = settings.get("Room");
            if (room == null || !room.isJsonPrimitive() || !room.getAsJsonPrimitive().isString()
                    || !LEGACY_ROOM.equals(room.getAsString())) return;
            settings.addProperty("Room", ROOM);
            Files.writeString(file, GSON.toJson(parsed));
            LOGGER.info("Updated legacy chat room in {}", file.getFileName());
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not update legacy chat room in {}", file, exception);
        }
    }

    private static JsonObject object(JsonObject parent, String key) {
        if (parent == null) return null;
        JsonElement value = parent.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }
}
