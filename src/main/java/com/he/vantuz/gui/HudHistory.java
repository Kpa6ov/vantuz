// Java 21 | Minecraft 1.21.11 | Fabric
package com.he.vantuz.gui;

import com.he.vantuz.module.Module;
import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.extras.Nametags;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.module.render.MediaPlayer;
import com.he.vantuz.setting.Setting;
import com.google.gson.JsonElement;
import java.util.*;

final class HudHistory {
    private static final Set<String> FIELDS = Set.of(HudAnchor.SETTING, "Offset X", "Offset Y", "Widget Scale",
            "Scale", "Position Lock", "Panel Zoom", "Panel Color", "Panel Opacity", "Opacity", "Panel Radius", "Panel Border");

    // Exclude the media bridge, key bindings and app filter: restoring an editor
    // change must not send playback commands or rewrite user input settings.
    static List<Setting<?>> fields(Module owner) {
        List<Setting<?>> media = owner instanceof MediaPlayer player ? player.mediaSettings() : List.of();
        return owner.settings.all().stream().filter(s -> FIELDS.contains(s.name) || media.contains(s)
                || owner instanceof Nametags tags && (s == tags.nameplateMode || s == tags.serverSuffix
                    || s == tags.nameplateScale || s == tags.health || s == tags.distance || s == tags.ping
                    || s == tags.prefix || s == tags.plateOpacity)
                || owner instanceof com.he.vantuz.module.extras.TargetHUD target && s == target.layout
                || owner instanceof com.he.vantuz.module.render.StatisticsHud stats
                    && (s == stats.layout || s == stats.currentOnly || Arrays.asList(stats.rows).contains(s))
                || owner instanceof com.he.vantuz.module.render.FightTracker fight
                    && (s == fight.layout || s == fight.swapped || s == fight.heads || s == fight.names
                        || s == fight.time || s == fight.selfColor || s == fight.opponentColor
                        || s == fight.totemColor || Arrays.asList(fight.rows).contains(s)))
                .toList();
    }

    private record State(Module owner, boolean enabled, Map<Setting<?>, JsonElement> values) {
        State(Module owner) {
            this(owner, owner.isEnabled(), new LinkedHashMap<>());
            for (Setting<?> s : fields(owner)) values.put(s, s.toJson());
        }

        void restore() {
            values.forEach((s, value) -> {
                if (!value.equals(s.toJson())) s.fromJson(value);
            });
            owner.setEnabled(enabled);
        }
    }

    private final List<Module> elements;
    private final List<State> original;
    private final Deque<List<State>> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private List<State> before;
    private List<State> saved;

    private List<State> captureAll() {
        return elements.stream().map(owner -> {
            Map<Setting<?>,JsonElement> values=new LinkedHashMap<>();
            for (Setting<?> s:owner.settings.all()) { var json=s.toJson(); if(json!=null)values.put(s,json.deepCopy()); }
            return new State(owner,owner.isEnabled(),values);
        }).toList();
    }

    /** View scale, pan, overlay positions and selection are not persistent module settings. */
    void saveIfChanged() {
        if (VantuzClient.CONFIG==null) return;
        var current=captureAll();
        if (!current.equals(saved) && VantuzClient.CONFIG.saveChecked()) saved=current;
    }

    /** Reset only geometry and the selected presentation, not field masks, binds or enabled state. */
    void resetSelected(Module owner) {
        if (owner==null || !elements.contains(owner) || VantuzClient.CONFIG==null) return;
        boolean locked=owner.settings.get("Position Lock") instanceof BoolSetting lock && lock.get();
        edit(() -> {
            for (Setting<?> s:fields(owner)) {
                boolean geometry=s.name.equals(HudAnchor.SETTING) || s.name.equals("Offset X")
                        || s.name.equals("Offset Y") || s.name.equals("Widget Scale") || s.name.equals("Scale")
                        || s.name.equals("Panel Zoom");
                boolean mode=owner instanceof Nametags tags
                        && (s==tags.nameplateMode || s==tags.nameplateScale || s==tags.serverSuffix)
                        || owner instanceof com.he.vantuz.module.render.StatisticsHud stats && s==stats.layout
                        || owner instanceof com.he.vantuz.module.extras.TargetHUD target && s==target.layout
                        || owner instanceof com.he.vantuz.module.render.FightTracker fight && s==fight.layout
                        || owner instanceof MediaPlayer player && (s==player.layout || s==player.mediaScale);
                if (!(geometry || mode) || locked) continue;
                JsonElement value=VantuzClient.CONFIG.hudDefault(owner,s);
                if (value!=null && !value.equals(s.toJson())) s.fromJson(value);
            }
        });
    }

    HudHistory(List<Module> elements) {
        this.elements = elements;
        original = capture();
        saved = captureAll();
    }
    private List<State> capture() { return elements.stream().map(State::new).toList(); }
    void begin() { if (before == null) before = capture(); }
    void end() {
        if (before != null && !before.equals(capture())) {
            if (undo.size() >= 80) undo.removeLast();
            undo.push(before);
            redo.clear();
        }
        before = null;
    }
    void edit(Runnable action) {
        begin();
        action.run();
        end();
    }
    /** Only positions from this edit session: never toggle modules or overwrite style on reset. */
    void resetPositions() {
        edit(() -> original.forEach(state -> state.values.forEach((s,val) -> {
            if ((s.name.equals(HudAnchor.SETTING) || s.name.equals("Offset X") || s.name.equals("Offset Y"))
                    && !val.equals(s.toJson())) s.fromJson(val);
        })));
    }
    void reset() { edit(() -> original.forEach(State::restore)); }
    void step(boolean forward) {
        end();
        var from = forward ? redo : undo;
        if (from.isEmpty()) return;
        (forward ? undo : redo).push(capture());
        from.pop().forEach(State::restore);
    }
}
