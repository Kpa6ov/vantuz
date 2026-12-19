package com.he.vantuz.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.file.Files;
import java.nio.file.Path;

/** Temp directories only: no game, no real run/config, no network. */
public final class LegacyVantuzMigrationCheck {
    private static final String OLD_MANIFEST =
            "https://raw.githubusercontent.com/Kpa6ov/cheatclient/main/dist/latest.json";
    private static final String OLD_CONFIG = """
            {
              "modules": {
                "ClientChat": {"enabled": true, "settings": {"Room": "cheatclient", "Nick": "keep"}},
                "AutoUpdate": {"enabled": false, "settings": {"Manifest": "%s"}}
              },
              "theme": {"preset": "MINT"},
              "activeProfile": "бой"
            }
            """.formatted(OLD_MANIFEST);
    private static final String OLD_PROFILE = """
            {"kind": "HUD", "modules": {"ClientChat": {"enabled": true, "settings": {"Room": "cheatclient", "Nick": "keep"}}}}
            """;

    public static void main(String[] args) throws Exception {
        oldOnly();
        bothPresent();
        nothingToDo();
        malformedConfigStillMoves();
        System.out.println("LegacyVantuzMigrationCheck PASS: config/profiles/room, screenshots index+sidecars,"
                + " both preserved, root ignored, empty no-op, repeat no-op, malformed JSON tolerated");
    }

    private static void oldOnly() throws Exception {
        Path root = Files.createTempDirectory("vantuz-migration-old-");
        Path config = Files.createDirectories(root.resolve("config"));
        Path screenshots = Files.createDirectories(root.resolve("screenshots"));
        write(config.resolve("cheatclient.json"), OLD_CONFIG);
        write(config.resolve("cheatclient/profiles/p.json"), OLD_PROFILE);
        String keepProfile = "{\n  \"modules\": {\"ClientChat\": {\"enabled\": true, \"settings\": {\"Room\": \"custom-room\"}}}\n}\n";
        String chatlessProfile = "{\"modules\":{\"Panic\":{\"enabled\":false}}}\n";
        write(config.resolve("cheatclient/profiles/keep.json"), keepProfile);
        write(config.resolve("cheatclient/profiles/nochat.json"), chatlessProfile);
        write(config.resolve("cheatclient/hud/layout.json"), "layout");
        write(config.resolve("cheatclient/media/media.ps1"), "script");
        write(config.resolve("cheatclient-favorites.txt"), "KillAura\nHUD\n");
        write(config.resolve("cheatclient-packets.log"), "packet\n");
        write(root.resolve(".cheatclient-update/update.log"), "updater");

        // The gallery index lives inside screenshots/, with its recovery sidecars.
        write(screenshots.resolve(".cheatclient-gallery-v1"), "{\"marks\":{\"a\":{\"favorite\":true}}}");
        write(screenshots.resolve(".cheatclient-gallery-v1.bak"), "old-backup");
        write(screenshots.resolve(".cheatclient-gallery-v1.move"), "{\"move\":true}");
        write(screenshots.resolve(".cheatclient-gallery-v1.lock"), "");
        write(screenshots.resolve("photos/keep.png"), "png");
        // A stray file in the game root is not the gallery index and must be ignored.
        write(root.resolve(".cheatclient-gallery-v1"), "stray-root");

        assert LegacyVantuzMigration.migrate(config, root) == 9 : "all nine legacy entries moved";
        Path movedConfig = config.resolve("vantuz.json");
        JsonObject moved = JsonParser.parseString(Files.readString(movedConfig)).getAsJsonObject();
        assert "vantuz".equals(room(moved)) : "migrated chat room follows the new default";
        assert "keep".equals(moved.getAsJsonObject("modules").getAsJsonObject("ClientChat")
                .getAsJsonObject("settings").get("Nick").getAsString()) : "other ClientChat settings kept";
        assert OLD_MANIFEST.equals(moved.getAsJsonObject("modules").getAsJsonObject("AutoUpdate")
                .getAsJsonObject("settings").get("Manifest").getAsString()) : "official legacy manifest kept as-is";
        assert "MINT".equals(moved.getAsJsonObject("theme").get("preset").getAsString()) : "theme kept";
        assert "бой".equals(moved.get("activeProfile").getAsString()) : "active profile kept";

        JsonObject profile = JsonParser.parseString(
                Files.readString(config.resolve("vantuz/profiles/p.json"))).getAsJsonObject();
        assert "vantuz".equals(room(profile)) : "profile chat room migrated";
        assert "HUD".equals(profile.get("kind").getAsString()) : "profile kind kept";
        assert "keep".equals(profile.getAsJsonObject("modules").getAsJsonObject("ClientChat")
                .getAsJsonObject("settings").get("Nick").getAsString()) : "profile settings kept";
        assert Files.readString(config.resolve("vantuz/profiles/keep.json")).equals(keepProfile)
                : "a profile with another room is not rewritten";
        assert Files.readString(config.resolve("vantuz/profiles/nochat.json")).equals(chatlessProfile)
                : "a profile without ClientChat is not rewritten";
        assert Files.readString(config.resolve("vantuz/hud/layout.json")).equals("layout");
        assert Files.readString(config.resolve("vantuz/media/media.ps1")).equals("script");
        assert Files.readString(config.resolve("vantuz-favorites.txt")).equals("KillAura\nHUD\n");
        assert Files.readString(config.resolve("vantuz-packets.log")).equals("packet\n");
        assert Files.readString(root.resolve(".vantuz-update/update.log")).equals("updater");

        assert Files.readString(screenshots.resolve(".vantuz-gallery-v1"))
                .equals("{\"marks\":{\"a\":{\"favorite\":true}}}");
        assert Files.readString(screenshots.resolve(".vantuz-gallery-v1.bak")).equals("old-backup");
        assert Files.readString(screenshots.resolve(".vantuz-gallery-v1.move")).equals("{\"move\":true}");
        assert Files.exists(screenshots.resolve(".vantuz-gallery-v1.lock"));
        assert Files.readString(screenshots.resolve("photos/keep.png")).equals("png") : "unrelated screenshots stay";
        for (String suffix : new String[]{"", ".bak", ".move", ".lock"}) {
            assert Files.notExists(screenshots.resolve(".cheatclient-gallery-v1" + suffix))
                    : "legacy gallery entry left behind: " + suffix;
        }
        assert Files.readString(root.resolve(".cheatclient-gallery-v1")).equals("stray-root")
                : "the game-root lookalike is not touched";
        assert Files.notExists(root.resolve(".vantuz-gallery-v1")) : "gallery is never migrated into the game root";
        for (String name : new String[]{"cheatclient.json", "cheatclient", "cheatclient-favorites.txt",
                "cheatclient-packets.log", ".cheatclient-update"}) {
            assert !Files.exists(config.resolve(name)) && !Files.exists(root.resolve(name))
                    : "legacy entry left behind: " + name;
        }

        assert LegacyVantuzMigration.migrate(config, root) == 0 : "moved entries do not migrate twice";
        assert "vantuz".equals(room(JsonParser.parseString(Files.readString(movedConfig)).getAsJsonObject()));
    }

    private static void bothPresent() throws Exception {
        Path root = Files.createTempDirectory("vantuz-migration-both-");
        Path config = Files.createDirectories(root.resolve("config"));
        Path screenshots = Files.createDirectories(root.resolve("screenshots"));
        String oldConfig = OLD_CONFIG;
        String newConfig = OLD_CONFIG.replace("MINT", "NEW");
        write(config.resolve("cheatclient.json"), oldConfig);
        write(config.resolve("vantuz.json"), newConfig);
        write(config.resolve("cheatclient/profiles/p.json"), OLD_PROFILE);
        String newProfile = OLD_PROFILE.replace("\"HUD\"", "\"COMBAT\"");
        write(config.resolve("vantuz/profiles/p.json"), newProfile);
        write(config.resolve("cheatclient/old.txt"), "old");
        write(config.resolve("vantuz/new.txt"), "new");
        write(config.resolve("cheatclient-favorites.txt"), "old");
        write(config.resolve("vantuz-favorites.txt"), "new");
        write(config.resolve("cheatclient-packets.log"), "old");
        write(config.resolve("vantuz-packets.log"), "new");
        write(root.resolve(".cheatclient-update/old.txt"), "old");
        write(root.resolve(".vantuz-update/new.txt"), "new");
        for (String suffix : new String[]{"", ".bak", ".move", ".lock"}) {
            write(screenshots.resolve(".cheatclient-gallery-v1" + suffix), "old" + suffix);
            write(screenshots.resolve(".vantuz-gallery-v1" + suffix), "new" + suffix);
        }

        assert LegacyVantuzMigration.migrate(config, root) == 0 : "existing new paths are never replaced or rewritten";
        assert "cheatclient".equals(room(JsonParser.parseString(Files.readString(config.resolve("vantuz.json")))
                .getAsJsonObject())) : "an existing new config is not rewritten";
        assert "NEW".equals(JsonParser.parseString(Files.readString(config.resolve("vantuz.json")))
                .getAsJsonObject().getAsJsonObject("theme").get("preset").getAsString());
        assert Files.readString(config.resolve("cheatclient.json")).equals(oldConfig);
        assert Files.readString(config.resolve("vantuz/profiles/p.json")).equals(newProfile)
                : "an existing new profile is not rewritten";
        assert Files.readString(config.resolve("cheatclient/profiles/p.json")).equals(OLD_PROFILE)
                : "an unmoved legacy profile is not rewritten";
        assert Files.readString(config.resolve("vantuz/new.txt")).equals("new");
        assert !Files.exists(config.resolve("vantuz/old.txt")) : "old directory merged into new";
        assert Files.readString(config.resolve("cheatclient/old.txt")).equals("old");
        assert Files.readString(config.resolve("vantuz-favorites.txt")).equals("new");
        assert Files.readString(config.resolve("cheatclient-favorites.txt")).equals("old");
        assert Files.readString(config.resolve("vantuz-packets.log")).equals("new");
        assert Files.readString(config.resolve("cheatclient-packets.log")).equals("old");
        assert Files.readString(root.resolve(".vantuz-update/new.txt")).equals("new");
        assert !Files.exists(root.resolve(".vantuz-update/old.txt"));
        assert Files.readString(root.resolve(".cheatclient-update/old.txt")).equals("old");
        for (String suffix : new String[]{"", ".bak", ".move", ".lock"}) {
            assert Files.readString(screenshots.resolve(".vantuz-gallery-v1" + suffix)).equals("new" + suffix);
            assert Files.readString(screenshots.resolve(".cheatclient-gallery-v1" + suffix)).equals("old" + suffix);
        }
    }

    private static void nothingToDo() throws Exception {
        Path root = Files.createTempDirectory("vantuz-migration-empty-");
        Path config = Files.createDirectories(root.resolve("config"));
        assert LegacyVantuzMigration.migrate(config, root) == 0 : "no legacy state is a no-op";
        try (var entries = Files.list(root)) {
            assert entries.count() == 1 : "no-op must not create anything";
        }
        try (var entries = Files.list(config)) {
            assert entries.count() == 0 : "no-op must not create anything in config";
        }
    }

    private static void malformedConfigStillMoves() throws Exception {
        Path root = Files.createTempDirectory("vantuz-migration-broken-");
        Path config = Files.createDirectories(root.resolve("config"));
        write(config.resolve("cheatclient.json"), "{not json");
        write(config.resolve("cheatclient/profiles/p.json"), OLD_PROFILE);
        assert LegacyVantuzMigration.migrate(config, root) == 2 : "a broken config still moves and does not throw";
        assert Files.readString(config.resolve("vantuz.json")).equals("{not json") : "broken config content preserved";
        JsonObject profile = JsonParser.parseString(
                Files.readString(config.resolve("vantuz/profiles/p.json"))).getAsJsonObject();
        assert "vantuz".equals(room(profile)) : "the profile still gets the room rewrite";
    }

    private static void write(Path file, String text) throws Exception {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private static String room(JsonObject root) {
        return root.getAsJsonObject("modules").getAsJsonObject("ClientChat").getAsJsonObject("settings")
                .get("Room").getAsString();
    }
}
