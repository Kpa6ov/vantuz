package com.he.vantuz.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.he.vantuz.VantuzClient;
import com.he.vantuz.gui.HudLayouts;
import com.he.vantuz.gui.Theme;
import com.he.vantuz.module.Module;
import com.he.vantuz.module.extras.AutoArmor;
import com.he.vantuz.module.extras.Nametags;
import com.he.vantuz.module.extras.TargetHUD;
import com.he.vantuz.module.misc.Panic;
import com.he.vantuz.module.render.HUD;
import com.he.vantuz.module.render.HudStats;
import com.he.vantuz.module.render.HudWidget;
import com.he.vantuz.module.render.MediaPlayer;
import com.he.vantuz.setting.Setting;
import com.he.vantuz.util.Friends;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Two layers on purpose:
 * <ul>
 *     <li>{@code vantuz.json} keeps the live state plus global things (theme, friends, panels);</li>
 *     <li>{@code vantuz/profiles/<name>.json} keeps module snapshots that can be swapped
 *     mid-game. {@link ProfileService} exposes the cards and hotkeys; this class only stores,
 *     including the active profile name.</li>
 * </ul>
 *
 * <p>Settings are universal: nothing is loaded or swapped automatically when the player
 * joins a world or a server. A snapshot is applied only by hand (Configs tab or
 * {@code -cfg load}).</p>
 */
public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern PROFILE_NAME = Pattern.compile("[\\p{L}\\p{N}_-]{1,32}");
    /**
     * Profile files carry their kind at the root. Missing in files written before the
     * split, and such files are treated as combat profiles ({@link ProfileService.Kind#COMBAT}).
     */
    private static final String PROFILE_KIND = "kind";
    /** Set once after the one-time HUD migration, so later launches never touch HUD state. */
    private static final String HUD_DEFAULTS_OFF = "hudDefaultsOff";
    private static final String PANIC_RESUME = "resume";
    private static final Set<String> EQUIPMENT_APPEARANCE = Set.of("ItemArmor", "ItemOffhand", "ItemEnchantments", "ItemHudScale");
    private static final Set<String> NAMEPLATE_APPEARANCE = Set.of("PlateOpacity", "Ping", "Prefix", "NameplateMode", "ServerSuffix", "NameplateScale");

    private final Path path;
    private final Path profilesDir;
    public final Map<String, int[]> panelPositions = new HashMap<>();

    /**
     * Modules exactly as their constructors build them (everything off, every setting
     * at its default), captured before the saved state is applied. The "+ Новый"
     * profile is written from this snapshot, never from the live state.
     */
    private JsonObject pristineModules;
    private boolean hudDefaultsOff;

    private String activeProfile = "";
    private String guiTab = "MODULES";
    private String guiCategory = "COMBAT";

    public ConfigManager() {
        this(FabricLoader.getInstance().getConfigDir());
    }

    ConfigManager(Path configDir) {
        path = configDir.resolve("vantuz.json");
        profilesDir = configDir.resolve("vantuz").resolve("profiles");
    }

    public String activeProfile() {
        return activeProfile;
    }

    /** Last ClickGUI tab/category; restored on the next open and across restarts. */
    public String guiTab() {
        return guiTab;
    }

    public String guiCategory() {
        return guiCategory;
    }

    public void setGuiSelection(String tab, String category) {
        guiTab = tab;
        guiCategory = category;
    }

    public synchronized void save() { saveChecked(); }

    /** Report an actual successful replacement to callers with a persisted-state baseline. */
    public synchronized boolean saveChecked() {
        try {
            JsonObject root = readForUpdate();
            // The currently registered module list is authoritative. Never restore an
            // obsolete module, an old "Profiles" entry, or a stale Panic resume list.
            JsonObject live = new JsonObject();
            writeState(live);
            JsonObject modules = live.getAsJsonObject("modules");
            JsonObject oldModules = objectOrEmpty(root.get("modules"));
            for (String name : modules.keySet()) {
                JsonObject entry = modules.getAsJsonObject(name);
                JsonObject old = objectOrEmpty(oldModules.get(name));
                for (String key : old.keySet()) {
                    if (!entry.has(key) && !PANIC_RESUME.equals(key))
                        entry.add(key, old.get(key));
                }
                JsonObject settings = entry.getAsJsonObject("settings");
                JsonObject oldSettings = objectOrEmpty(old.get("settings"));
                for (String key : oldSettings.keySet())
                    if (!settings.has(key)) settings.add(key, oldSettings.get(key));
            }
            root.add("modules", modules);

            JsonObject panels = new JsonObject();
            panelPositions.forEach((name, position) -> {
                JsonArray array = new JsonArray();
                array.add(position[0]);
                array.add(position[1]);
                panels.add(name, array);
            });
            root.add("panels", panels);

            JsonArray friends = new JsonArray();
            Friends.all().forEach(friends::add);
            root.add("friends", friends);

            root.add("theme", writeTheme(objectOrEmpty(root.get("theme"))));
            JsonObject gui = objectOrEmpty(root.get("gui"));
            gui.addProperty("tab", guiTab);
            gui.addProperty("category", guiCategory);
            root.add("gui", gui);
            root.addProperty("activeProfile", activeProfile);
            root.addProperty(HUD_DEFAULTS_OFF, hudDefaultsOff);
            replaceRoot(root);
            return true;
        } catch (IOException | RuntimeException error) {
            VantuzClient.LOGGER.warn("Could not save config; keeping previous configuration", error);
            return false;
        }
    }

    private static JsonObject objectOrEmpty(JsonElement value) {
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
    }

    /** Read strictly before replacing a file. A missing file differs from an unreadable one. */
    private JsonObject readForUpdate() throws IOException {
        try (var reader = Files.newBufferedReader(path, java.nio.charset.StandardCharsets.UTF_8);
             var json = new com.google.gson.stream.JsonReader(reader)) {
            json.setStrictness(com.google.gson.Strictness.STRICT);
            JsonObject root = JsonParser.parseReader(json).getAsJsonObject();
            if (json.peek() != com.google.gson.stream.JsonToken.END_DOCUMENT)
                throw new IOException("Unexpected data after config object");
            return root;
        } catch (java.nio.file.NoSuchFileException absent) {
            if (Files.exists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) throw absent;
            JsonObject root = new JsonObject();
            root.addProperty(HUD_DEFAULTS_OFF, hudDefaultsOff);
            return root;
        }
    }

    private void replaceRoot(JsonObject root) throws IOException {
        Files.createDirectories(path.getParent());
        Path tmp = Files.createTempFile(path.getParent(), "vantuz-config-", ".tmp");
        try {
            Files.writeString(tmp, GSON.toJson(root));
            try {
                Files.move(tmp, path, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                Files.move(tmp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            try { Files.deleteIfExists(tmp); }
            catch (IOException error) { VantuzClient.LOGGER.warn("Could not remove temporary configuration write", error); }
        }
    }

    private static JsonObject writeTheme(JsonObject theme) {
        theme.addProperty("preset", Theme.preset.name());
        theme.addProperty("accent", Theme.accentOverride);
        theme.addProperty("opacity", Theme.opacity);
        theme.addProperty("uiScale", Theme.uiScale);
        theme.addProperty("sounds", Theme.sounds);
        JsonObject glass = objectOrEmpty(theme.get("glass"));
        for (var field : com.he.vantuz.gui.LiquidAppearance.write().entrySet())
            glass.add(field.getKey(), field.getValue());
        theme.add("glass", glass);
        return theme;
    }

    /** Updates only appearance after an explicit UI action. Preserve unrelated JSON and unreadable files. */
    public synchronized boolean saveAppearance() {
        try {
            JsonObject root = readForUpdate();
            root.add("theme", writeTheme(objectOrEmpty(root.get("theme"))));
            replaceRoot(root);
            return true;
        } catch (IOException | RuntimeException error) {
            VantuzClient.LOGGER.warn("Could not save appearance; keeping previous configuration", error);
            return false;
        }
    }

    private static void readTheme(JsonObject theme) {
        Theme.Preset preset = Theme.Preset.MINT;
        var name = theme.get("preset");
        if (name != null && name.isJsonPrimitive() && name.getAsJsonPrimitive().isString()) {
            try { preset = Theme.Preset.valueOf(name.getAsString()); }
            catch (IllegalArgumentException unknown) { /* old or unknown name; keep the default */ }
        }
        Theme.setPreset(preset);
        var accent = theme.get("accent");
        if (accent != null && accent.isJsonPrimitive() && accent.getAsJsonPrimitive().isNumber()) {
            try {
                int value = accent.getAsBigDecimal().intValueExact();
                if (value != 0) Theme.setAccent(value);
            } catch (ArithmeticException | NumberFormatException invalid) { /* keep the preset's accent */ }
        }
        Theme.setOpacity(themeFloat(theme, "opacity", 0.92f));
        Theme.setUiScale(themeFloat(theme, "uiScale", 1f));
        var sound = theme.get("sounds");
        Theme.sounds = sound == null || !sound.isJsonPrimitive() || !sound.getAsJsonPrimitive().isBoolean() || sound.getAsBoolean();
        com.he.vantuz.gui.LiquidAppearance.read(theme.get("glass"));
    }

    private static float themeFloat(JsonObject theme, String key, float fallback) {
        JsonElement element = theme.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) return fallback;
        try {
            float value = element.getAsFloat();
            return Float.isFinite(value) ? value : fallback;
        } catch (NumberFormatException invalid) { return fallback; }
    }

    public void load() {
        // The constructors are the only place that still knows the defaults: capture
        // them before the saved state overwrites every setting.
        capturePristineState();
        if (!Files.exists(path)) {
            // Fresh install: there is nothing to migrate, but the flag must already be
            // true so the first save never looks like an old config on the next launch.
            hudDefaultsOff = true;
            return;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(path)).getAsJsonObject();

            hudDefaultsOff = root.has(HUD_DEFAULTS_OFF)
                    && root.get(HUD_DEFAULTS_OFF).isJsonPrimitive()
                    && root.get(HUD_DEFAULTS_OFF).getAsBoolean();

            if (root.has("theme") && root.get("theme").isJsonObject()) {
                readTheme(root.getAsJsonObject("theme"));
            }

            if (root.has("gui")) {
                JsonObject gui = root.getAsJsonObject("gui");
                if (gui.has("tab")) {
                    guiTab = gui.get("tab").getAsString();
                }
                if (gui.has("category")) {
                    guiCategory = gui.get("category").getAsString();
                }
            }

            applyState(root);

            if (root.has("friends")) {
                List<String> friends = new ArrayList<>();
                for (JsonElement element : root.getAsJsonArray("friends")) {
                    friends.add(element.getAsString());
                }
                Friends.setAll(friends);
            }

            if (root.has("panels")) {
                JsonObject panels = root.getAsJsonObject("panels");
                for (String key : panels.keySet()) {
                    JsonArray array = panels.getAsJsonArray(key);
                    panelPositions.put(key, new int[]{array.get(0).getAsInt(), array.get(1).getAsInt()});
                }
            }

            // The saved state is already the active profile's state; do not reload it
            // on startup and throw away edits made after the last profile switch.
            loadProfilePreferences(root);

            if (!hudDefaultsOff) {
                migrateHudDefaults();
            }
        } catch (Exception exception) {
            VantuzClient.LOGGER.warn("Failed to load config", exception);
        }
    }

    /**
     * One-time migration for configs written before visual HUD elements became opt-in:
     * turn every HUD overlay off once, then remember it under {@code hudDefaultsOff}.
     * From the next launch on the flag is present and the user's own HUD choices win.
     */
    private void migrateHudDefaults() {
        int disabled = 0;
        Panic panic = VantuzClient.MODULES.get(Panic.class);
        if (panic != null && panic.isEnabled()) {
            // Dormant widgets must follow the same one-time migration without running them.
            List<Module> saved = panic.resumeModules();
            panic.replaceResume(saved.stream().filter(module -> !isVisualHud(module)).toList());
            disabled += saved.size() - panic.resumeModules().size();
        }
        for (Module module : VantuzClient.MODULES.all()) {
            if (module.isEnabled() && isVisualHud(module)) {
                module.setEnabled(false);
                disabled++;
            }
        }
        hudDefaultsOff = true;
        VantuzClient.LOGGER.info("HUD defaults migration: disabled {} widget(s)", disabled);
        // Persist both the flag and the now-all-off state right away, so a crash before
        // the next save cannot leave the old widget pile enabled.
        save();
    }

    /**
     * Everything the HUD editor lists as an element ({@link HudWidget} implementations,
     * {@link HudStats}, {@link TargetHUD}, {@link Nametags}) plus the watermark/array-list
     * overlay {@link HUD}. These are the visual readouts that must not switch on by
     * themselves.
     */
    private static boolean isVisualHud(Module module) {
        return module instanceof HudWidget
                || module instanceof HudStats
                || module instanceof TargetHUD
                || module instanceof Nametags
                || module instanceof HUD;
    }

    /**
     * Writes a new profile from the captured constructor defaults: every module of the
     * given kind is {@code enabled: false} and every setting holds its default value.
     * Nothing of the live state is copied. The file is applied immediately and becomes
     * the active profile, so the modules of that kind really do switch off and the
     * settings reset; the other kind's live state is not touched.
     */
    public String createBlankProfile(String rawName) {
        return createBlankProfile(rawName, ProfileService.Kind.COMBAT);
    }

    /** Same as {@link #createBlankProfile(String)}, but the snapshot holds one kind only. */
    public String createBlankProfile(String rawName, ProfileService.Kind kind) {
        String name = normalizeName(rawName);
        if (name == null) {
            return "Profile name: 1-32 letters, digits, _ -";
        }
        ProfileService.Kind safeKind = kind == null ? ProfileService.Kind.COMBAT : kind;
        JsonObject root = blankState(safeKind);
        try {
            Files.createDirectories(profilesDir);
            Files.writeString(profileFile(name), GSON.toJson(root));
        } catch (IOException exception) {
            VantuzClient.LOGGER.warn("Failed to save blank profile {}", name, exception);
            return "Could not save profile " + name;
        }
        // Apply at once: only this kind's modules switch off and reset; the user then
        // enables what they want and saves with "Сохранить текущее".
        int applied = applyState(root, safeKind);
        activeProfile = name;
        // Persist the applied state and the new active profile, otherwise a restart
        // would bring the old live state back from vantuz.json.
        save();
        invalidateProfileCache();
        VantuzClient.LOGGER.info("Created blank {} profile {}: {} module state(s) reset, {} left untouched",
                safeKind.jsonName(), name, applied, untouchedCount(safeKind));
        return "Created blank profile " + name;
    }

    /** Snapshot with every module of {@code kind} disabled and every setting at its constructor default. */
    private JsonObject blankState(ProfileService.Kind kind) {
        JsonObject root = new JsonObject();
        root.addProperty(PROFILE_KIND, kind.jsonName());
        JsonObject modules = new JsonObject();
        for (Module module : VantuzClient.MODULES.all()) {
            if (!kind.includes(module)) {
                continue;
            }
            JsonObject entry = new JsonObject();
            entry.addProperty("enabled", false);
            JsonObject settings = new JsonObject();
            JsonObject pristine = pristineModules == null ? null
                    : pristineModules.getAsJsonObject(module.name);
            if (pristine != null && pristine.has("settings")
                    && pristine.get("settings").isJsonObject()) {
                JsonObject defaults = pristine.getAsJsonObject("settings");
                for (String key : defaults.keySet()) {
                    settings.add(key, defaults.get(key).deepCopy());
                }
            }
            entry.add("settings", settings);
            modules.add(module.name, entry);
        }
        root.add("modules", modules);
        return root;
    }

    /**
     * Keeps the module state as the constructors left it: nothing loaded yet, so every
     * enabled flag is false and every setting still holds the value passed to its
     * constructor.
     */
    private void capturePristineState() {
        if (pristineModules != null || VantuzClient.MODULES == null) {
            return;
        }
        JsonObject root = new JsonObject();
        writeState(root);
        pristineModules = root.getAsJsonObject("modules");
    }

    /** Constructor value only, never a value read from the active profile. */
    public JsonElement hudDefault(Module owner, Setting<?> field) {
        if (owner == null || field == null || !com.he.vantuz.module.ModuleManager.isHudElement(owner)
                || !owner.settings.all().contains(field) || pristineModules == null
                || !pristineModules.has(owner.name)) return null;
        JsonObject defaults = pristineModules.getAsJsonObject(owner.name).getAsJsonObject("settings");
        JsonElement value = defaults.get(field.name);
        return value == null ? null : value.deepCopy();
    }

    /**
     * Overwrites the profile with the live state of its own kind only: a combat profile
     * stores gameplay modules, a HUD profile stores the HUD widgets (enabled flags plus
     * offsets/scale). A brand new name (chat {@code -cfg save}) is a combat profile.
     */
    public String saveProfile(String rawName) {
        String name = normalizeName(rawName);
        if (name == null) {
            return "Profile name: 1-32 letters, digits, _ -";
        }
        ProfileService.Kind kind = kindOfProfileFile(name);
        JsonObject root = new JsonObject();
        root.addProperty(PROFILE_KIND, kind.jsonName());
        writeState(root, kind);
        try {
            Files.createDirectories(profilesDir);
            Files.writeString(profileFile(name), GSON.toJson(root));
        } catch (IOException exception) {
            VantuzClient.LOGGER.warn("Failed to save profile {}", name, exception);
            return "Could not save profile " + name;
        }
        activeProfile = name;
        invalidateProfileCache();
        VantuzClient.LOGGER.info("Saved {} profile {}: {} module state(s), {} left untouched",
                kind.jsonName(), name,
                root.getAsJsonObject("modules").size(), untouchedCount(kind));
        return "Saved profile " + name;
    }

    public String loadProfile(String rawName) {
        String name = normalizeName(rawName);
        if (name == null) {
            return "Unknown profile";
        }
        Path file = profileFile(name);
        if (!Files.exists(file)) {
            return "No profile named " + name;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            // A missing snapshot is not a blank profile. Never attach the previous
            // selection (including a paused resume list) to a different profile name.
            if (!root.has("modules") || !root.get("modules").isJsonObject()) {
                return "Profile " + name + " is broken";
            }
            // Missing "kind" = legacy file = combat, so HUD widgets stay as they are.
            ProfileService.Kind kind = ProfileService.kindOf(root);
            int applied = applyState(root, kind);
            // The skip is the point of the split: a HUD snapshot must never touch a
            // combat module and vice versa. The log line is the runtime evidence.
            String otherKind = kind == ProfileService.Kind.HUD ? "combat module" : "HUD widget";
            VantuzClient.LOGGER.info("Loaded {} profile {}: {} {} state(s) applied, {} {} left untouched",
                    kind.jsonName(), name, applied, kind.jsonName(), untouchedCount(kind), otherKind);
        } catch (Exception exception) {
            VantuzClient.LOGGER.warn("Failed to load profile {}", name, exception);
            return "Profile " + name + " is broken";
        }
        activeProfile = name;
        invalidateProfileCache();
        return "Loaded profile " + name;
    }

    /** Moves a profile file; the live state is untouched. */
    public String renameProfile(String rawFrom, String rawTo) {
        String from = normalizeName(rawFrom);
        String to = normalizeName(rawTo);
        if (from == null || to == null) {
            return "Имя: 1-32 буквы, цифры, _ -";
        }
        if (from.equals(to)) {
            return "Имя не изменилось";
        }
        Path source = profileFile(from);
        Path destination = profileFile(to);
        if (!Files.exists(source)) {
            return "Нет конфига " + from;
        }
        if (Files.exists(destination)) {
            return "Имя занято: " + to;
        }
        try {
            Files.move(source, destination);
        } catch (IOException exception) {
            VantuzClient.LOGGER.warn("Failed to rename profile {} -> {}", from, to, exception);
            return "Не удалось переименовать";
        }
        if (from.equals(activeProfile)) {
            activeProfile = to;
        }
        invalidateProfileCache();
        return null;
    }

    public String deleteProfile(String rawName) {
        String name = normalizeName(rawName);
        if (name == null) {
            return "Unknown profile";
        }
        Path file = profileFile(name);
        if (!Files.exists(file)) {
            return "No profile named " + name;
        }
        try {
            Files.delete(file);
        } catch (IOException exception) {
            VantuzClient.LOGGER.warn("Failed to delete profile {}", name, exception);
            return "Could not delete profile " + name;
        }
        if (name.equals(activeProfile)) {
            activeProfile = "";
        }
        invalidateProfileCache();
        return "Deleted profile " + name;
    }

    public String cycleProfile(int direction) {
        List<String> names = profiles();
        if (names.isEmpty()) {
            return "No profiles yet: -cfg save <name>";
        }
        int index = names.indexOf(activeProfile);
        int next = index < 0
                ? (direction >= 0 ? 0 : names.size() - 1)
                : Math.floorMod(index + direction, names.size());
        return loadProfile(names.get(next));
    }

    public List<String> profiles() {
        if (!Files.isDirectory(profilesDir)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(profilesDir)) {
            return stream.map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith(".json"))
                    .map(name -> name.substring(0, name.length() - ".json".length()))
                    .sorted()
                    .toList();
        } catch (IOException exception) {
            return List.of();
        }
    }

    public boolean hasProfile(String rawName) {
        String name = normalizeName(rawName);
        return name != null && Files.exists(profileFile(name));
    }

    private void writeState(JsonObject root) {
        writeState(root, null);
    }

    /**
     * Writes module entries into {@code root}. A {@code kind} limits the snapshot to
     * that half of the modules; {@code null} writes every module (live config and the
     * pristine defaults).
     */
    private void writeState(JsonObject root, ProfileService.Kind kind) {
        JsonObject modules = new JsonObject();
        Panic panic = VantuzClient.MODULES.get(Panic.class);
        boolean paused = panic != null && panic.isEnabled();
        for (Module module : VantuzClient.MODULES.all()) {
            if (kind != null && !kind.includes(module)) {
                continue;
            }
            JsonObject entry = new JsonObject();
            // Named profiles store the intended selection. Live state keeps both the actual
            // disabled flags (safe for old readers) and a separate list to resume explicitly.
            entry.addProperty("enabled", kind != null && paused
                    ? panic.resumeModules().contains(module) : module.isEnabled());
            if (module == panic && paused) {
                JsonArray resume = new JsonArray();
                for (Module saved : panic.resumeModules()) resume.add(saved.name);
                entry.add(PANIC_RESUME, resume);
            }

            JsonObject settings = new JsonObject();
            for (Setting<?> setting : module.settings.all()) {
                settings.add(setting.name, setting.toJson());
            }
            entry.add("settings", settings);
            modules.add(module.name, entry);
        }
        root.add("modules", modules);
    }

    private void applyState(JsonObject root) {
        applyState(root, null);
    }

    /**
     * Applies the module entries of {@code root}. A {@code kind} skips every module of
     * the other half completely: enabled flags and settings stay exactly as they were.
     * Returns how many module states were applied.
     */
    private int applyState(JsonObject root, ProfileService.Kind kind) {
        if (!root.has("modules")) {
            return 0;
        }
        JsonObject modules = root.getAsJsonObject("modules");
        Panic panic = VantuzClient.MODULES.get(Panic.class);
        Set<String> savedResume = null;
        if (kind == null && panic != null && modules.has(panic.name)) {
            // Panic is registered after many modules. Never run their startup hooks first.
            JsonObject entry = modules.getAsJsonObject(panic.name);
            if (enabled(entry)) {
                panic.setEnabled(true);
                savedResume = readResume(entry);
            }
        }
        boolean paused = panic != null && panic.isEnabled();
        List<Module> nextResume = new ArrayList<>();
        int applied = 0;
        for (Module module : VantuzClient.MODULES.all()) {
            if (kind != null && !kind.includes(module)) {
                // Preserve just the other half. Missing entries in this profile must
                // not bring back modules remembered from a different profile.
                if (paused && panic.resumeModules().contains(module)) nextResume.add(module);
                continue;
            }
            if (module instanceof AutoArmor armor) {
                // Older combat snapshots did not know about the safety toggle. Do
                // not inherit a previous profile's opt-out; HUD profiles skip this.
                JsonElement savedArmor = modules.get(module.name);
                JsonElement savedSettings = savedArmor != null && savedArmor.isJsonObject()
                        ? savedArmor.getAsJsonObject().get("settings") : null;
                if (savedSettings == null || !savedSettings.isJsonObject()
                        || !savedSettings.getAsJsonObject().has("Keep Elytra")) {
                    armor.restoreLegacyKeepElytraDefault();
                }
            }
            if (!modules.has(module.name)) {
                continue;
            }
            JsonObject entry = modules.getAsJsonObject(module.name);
            if (module instanceof com.he.vantuz.module.render.PlayerESP
                    || module instanceof Nametags) restoreMissingOverheadSettings(module, entry);
            if (module instanceof com.he.vantuz.module.render.StatisticsHud stats
                    && (!entry.has("settings") || entry.get("settings").isJsonObject()
                        && !entry.getAsJsonObject("settings").has(stats.layout.name))) {
                stats.layout.set("Classic");
            }
            if (entry.has("settings")) {
                JsonObject settings = entry.getAsJsonObject("settings");
                for (Setting<?> setting : module.settings.all()) {
                    if (settings.has(setting.name)) {
                        setting.fromJson(settings.get(setting.name));
                    }
                }
                if (!settings.has("HUD Anchor") && settings.has("Offset X") && settings.has("Offset Y"))
                    HudLayouts.migrateOffsets(module, settings);
            }
            if (module != panic) {
                if (!paused) {
                    module.setEnabled(enabled(entry));
                } else if (savedResume != null ? savedResume.contains(module.name) : enabled(entry)) {
                    nextResume.add(module);
                }
            }
            applied++;
        }
        if (paused) panic.replaceResume(nextResume);
        return applied;
    }

    private static boolean enabled(JsonObject entry) {
        JsonElement value = entry.get("enabled");
        return value != null && value.isJsonPrimitive() && value.getAsBoolean();
    }

    /** A legacy or damaged snapshot must never turn on modules by guessing from live flags. */
    private static Set<String> readResume(JsonObject entry) {
        JsonElement value = entry.get(PANIC_RESUME);
        if (value == null || !value.isJsonArray()) return Set.of();
        Set<String> result = new HashSet<>();
        for (JsonElement name : value.getAsJsonArray()) {
            if (!name.isJsonPrimitive() || !name.getAsJsonPrimitive().isString()) return Set.of();
            result.add(name.getAsString());
        }
        return result;
    }

    /** Missing fields in legacy profiles mean defaults; an explicit empty filter is not missing. */
    private void restoreMissingOverheadSettings(Module module, JsonObject entry) {
        if (pristineModules == null || !pristineModules.has(module.name)) return;
        JsonObject source = entry.has("settings") && entry.get("settings").isJsonObject()
                ? entry.getAsJsonObject("settings") : new JsonObject();
        JsonObject defaults = pristineModules.getAsJsonObject(module.name).getAsJsonObject("settings");
        for (Setting<?> field : module.settings.all()) {
            String name = field.name;
            boolean overhead = module instanceof com.he.vantuz.module.render.PlayerESP
                    ? name.startsWith("ItemFilter") || EQUIPMENT_APPEARANCE.contains(name)
                    : NAMEPLATE_APPEARANCE.contains(name);
            if (overhead && !source.has(name) && defaults.has(name)) field.fromJson(defaults.get(name));
        }
    }

    /** Legacy profiles must not inherit the previous profile's new visual controls. */
    public void restoreMissingMediaSettings(MediaPlayer player, JsonObject settings) {
        if (pristineModules == null || !pristineModules.has(player.name)) return;
        JsonObject defaults = pristineModules.getAsJsonObject(player.name).getAsJsonObject("settings");
        for (Setting<?> field : player.mediaSettings()) {
            // Scale predates the new player and is intentionally not reset by x/y-only layouts.
            if (field != player.mediaScale && !settings.has(field.name) && defaults.has(field.name))
                field.fromJson(defaults.get(field.name));
        }
    }

    /** How many live modules of the other kind a {@code kind} snapshot must not touch. */
    private static int untouchedCount(ProfileService.Kind kind) {
        if (VantuzClient.MODULES == null) {
            return 0;
        }
        int count = 0;
        for (Module module : VantuzClient.MODULES.all()) {
            if (!(module instanceof Panic) && !kind.includes(module)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Kind of an existing profile file; a missing file or field is a combat profile.
     * Used by "Сохранить текущее" so overwriting keeps the card's section.
     */
    private ProfileService.Kind kindOfProfileFile(String name) {
        Path file = profileFile(name);
        if (!Files.exists(file)) {
            return ProfileService.Kind.COMBAT;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            return ProfileService.kindOf(root);
        } catch (Exception exception) {
            return ProfileService.Kind.COMBAT;
        }
    }

    /**
     * Restores the active profile name. Configs written before the Profiles module
     * was removed kept the selection in that module's settings; the value is
     * migrated once and then persisted at the top level under {@code activeProfile}.
     */
    private void loadProfilePreferences(JsonObject root) {
        boolean hasActive = root.has("activeProfile") && root.get("activeProfile").isJsonPrimitive();
        if (hasActive) {
            activeProfile = root.get("activeProfile").getAsString();
        }

        JsonObject legacy = legacyProfilesSettings(root);
        if (legacy != null && !hasActive && legacy.has("Profile") && legacy.get("Profile").isJsonPrimitive()) {
            String name = legacy.get("Profile").getAsString();
            if (!"None".equalsIgnoreCase(name)) {
                activeProfile = name;
            }
        }
        // A profile file removed outside the game must not stay "active".
        if (!activeProfile.isEmpty() && !profiles().contains(activeProfile)) {
            activeProfile = "";
        }
    }

    /** Settings of the removed {@code Profiles} module, or null when absent. */
    private static JsonObject legacyProfilesSettings(JsonObject root) {
        if (!root.has("modules") || !root.get("modules").isJsonObject()) {
            return null;
        }
        JsonObject modules = root.getAsJsonObject("modules");
        if (!modules.has("Profiles") || !modules.get("Profiles").isJsonObject()) {
            return null;
        }
        JsonObject module = modules.getAsJsonObject("Profiles");
        if (!module.has("settings") || !module.get("settings").isJsonObject()) {
            return null;
        }
        return module.getAsJsonObject("settings");
    }

    private static void invalidateProfileCache() {
        ProfileService service = ProfileService.INSTANCE;
        if (service != null) {
            service.invalidate();
        }
    }

    private Path profileFile(String name) {
        return profilesDir.resolve(name + ".json");
    }

    private static String normalizeName(String raw) {
        if (raw == null) {
            return null;
        }
        String name = raw.trim().toLowerCase(Locale.ROOT).replace(' ', '-');
        if (name.equals("none")) {
            return null;
        }
        return PROFILE_NAME.matcher(name).matches() ? name : null;
    }
}
