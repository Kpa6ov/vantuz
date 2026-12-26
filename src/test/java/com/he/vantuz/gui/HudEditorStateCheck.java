package com.he.vantuz.gui;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.config.ConfigManager;
import com.he.vantuz.module.ModuleManager;
import com.he.vantuz.module.extras.Nametags;
import com.he.vantuz.module.extras.TargetHUD;
import com.he.vantuz.module.render.StatisticsHud;
import com.he.vantuz.module.render.HudStats;
import com.he.vantuz.setting.BoolSetting;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public final class HudEditorStateCheck {
    private static int checks;
    private static void must(boolean condition,String name) {
        checks++;
        if(!condition)throw new AssertionError(name);
    }
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("vantuz-hud-editor-check-").toAbsolutePath().normalize();
        try {
            var manager=new ModuleManager();
            var stats=new StatisticsHud(); var target=new TargetHUD(); var tags=new Nametags(); var readout=new HudStats();
            manager.all().addAll(List.of(stats,target,tags,readout));
            VantuzClient.MODULES=manager;
            var constructor=ConfigManager.class.getDeclaredConstructor(Path.class);
            constructor.setAccessible(true);
            var config=constructor.newInstance(dir);
            VantuzClient.CONFIG=config; config.load();
            var defMode=config.hudDefault(stats,stats.layout);
            var defX=config.hudDefault(stats,stats.settings.get("Offset X"));
            var defY=config.hudDefault(stats,stats.settings.get("Offset Y"));
            var defScale=config.hudDefault(stats,stats.settings.get("Widget Scale"));
            stats.layout.set("Horizontal");stats.setOffset(-37,51);stats.setScale(1.25f);
            stats.rows[1].set(false);stats.currentOnly.set(true);stats.appearance.opacity.set(67d);
            target.setOffset(71,-29);target.appearance.zoom.set(143d);readout.setOffset(-29,17);readout.appearance.zoom.set(169d);
            tags.nameplateMode.set("Мини");tags.serverSuffix.set(true);tags.nameplateScale.set(125d);tags.ping.set(false);
            config.save();
            Path file=dir.resolve("vantuz.json");
            var snapshot=Files.readAllBytes(file);
            var old=FileTime.fromMillis(1680000000000L);
            Files.setLastModifiedTime(file,old);
            var history=new HudHistory(List.of(stats,target,tags,readout));
            history.saveIfChanged();
            must(Arrays.equals(snapshot,Files.readAllBytes(file))&&Files.getLastModifiedTime(file).equals(old),"view-only no file write");
            history.resetSelected(stats);
            must(stats.layout.toJson().equals(defMode),"factory mode");
            must(stats.settings.get("Offset X").toJson().equals(defX)&&stats.settings.get("Offset Y").toJson().equals(defY),"factory position");
            must(stats.settings.get("Widget Scale").toJson().equals(defScale),"factory scale");
            must(!stats.rows[1].get()&&stats.currentOnly.get()&&stats.appearance.opacity.get()==67d,"field mask scope opacity unchanged");
            must(!stats.isEnabled()&&target.offsetX()==71&&target.offsetY()==-29&&tags.serverSuffix.get(),"only selected affected");
            history.step(false);must(stats.layout.is("Horizontal")&&stats.offsetX()==-37&&stats.offsetY()==51&&stats.scale()==1.25f,"single undo");
            history.step(true);must(stats.layout.toJson().equals(defMode),"redo");
            var lock=(BoolSetting)stats.settings.get("Position Lock"); lock.set(true);
            stats.setOffset(91,-13);history.resetSelected(stats);
            must(lock.get()&&stats.offsetX()==91&&stats.offsetY()==-13,"locked geometry unaffected");
            history.resetSelected(target);
            must(target.appearance.zoom.toJson().equals(config.hudDefault(target,target.appearance.zoom))
                    && readout.appearance.zoom.get()==169d,"TargetHUD zoom reset only selected");
            history.step(false);must(target.appearance.zoom.get()==143d,"TargetHUD zoom undo");
            history.resetSelected(readout);
            must(readout.appearance.zoom.toJson().equals(config.hudDefault(readout,readout.appearance.zoom))
                    && target.appearance.zoom.get()==143d,"HudStats reset separate");
            history.step(false);must(readout.appearance.zoom.get()==169d,"HudStats zoom undo");
            history.resetSelected(tags);
            must(tags.nameplateMode.is("Компакт")&&!tags.serverSuffix.get()&&tags.nameplateScale.get()==100d&&!tags.ping.get(),"NameTags defaults only mode-scale-suffix");
            history.step(false);must(tags.nameplateMode.is("Мини")&&tags.serverSuffix.get()&&tags.nameplateScale.get()==125d&&!tags.ping.get(),"NameTags undo preserves old switch");
            history.step(true);must(tags.nameplateMode.is("Компакт")&&!tags.serverSuffix.get(),"NameTags redo");
            history.saveIfChanged();must(!Files.getLastModifiedTime(file).equals(old),"actual edits saved");
            var changed=Files.readAllBytes(file);Files.setLastModifiedTime(file,old);history.saveIfChanged();
            must(Arrays.equals(changed,Files.readAllBytes(file))&&Files.getLastModifiedTime(file).equals(old),"second unchanged save skipped");
            stats.centerKey.set(org.lwjgl.glfw.GLFW.GLFW_KEY_F10);history.saveIfChanged();
            must(!Files.getLastModifiedTime(file).equals(old),"new shortcut saved even though not undoable");
            // Child screens can persist changes while this editor is suspended. Refresh the
            // last-saved snapshot on return, then an edit back to the old value must still save.
            tags.nameplateScale.set(115d);
            config.save();
            history.saveIfChanged();
            tags.nameplateScale.set(100d);
            history.saveIfChanged();
            var persisted=com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                    .getAsJsonObject("modules").getAsJsonObject(tags.name).getAsJsonObject("settings");
            must(persisted.get(tags.nameplateScale.name).getAsDouble()==100d,"child return snapshot and edit-back saved");
            byte[] repaired=Files.readAllBytes(file);
            byte[] malformed="{bad".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            Files.write(file,malformed);
            tags.nameplateScale.set(120d);history.saveIfChanged();
            must(Arrays.equals(malformed,Files.readAllBytes(file)),"malformed config not replaced");
            Files.write(file,repaired);
            history.saveIfChanged();
            persisted=com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                    .getAsJsonObject("modules").getAsJsonObject(tags.name).getAsJsonObject("settings");
            must(persisted.get(tags.nameplateScale.name).getAsDouble()==120d,"failed save baseline retried after repair");
            System.out.println("HudEditorStateCheck PASS "+checks+" checks: selected reset, independent masks, lock, nameplate history, no view-only writes, key persistence, child return, failed save retry");
        } finally {
            VantuzClient.MODULES=null; VantuzClient.CONFIG=null;
            if(dir.getFileName().toString().startsWith("vantuz-hud-editor-check-")){
                try(var entries=Files.walk(dir)){
                    for(Path f:entries.sorted(Comparator.reverseOrder()).toList()){
                        if(!f.normalize().startsWith(dir))throw new IllegalStateException("outside sandbox");
                        Files.deleteIfExists(f);
                    }
                }
            }
        }
    }
}
