package com.he.vantuz.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.he.vantuz.VantuzClient;
import com.he.vantuz.gui.LiquidAppearance;
import com.he.vantuz.gui.Theme;
import com.he.vantuz.module.ModuleManager;
import java.nio.file.Files;
import java.nio.file.Path;

public final class LiquidThemePersistenceCheck {
    private static final class Probe extends com.he.vantuz.module.Module {
        final com.he.vantuz.setting.BoolSetting flag = add(new com.he.vantuz.setting.BoolSetting("ProbeFlag", false));
        Probe() { super("Fixture", "", com.he.vantuz.module.Category.MISC); }
    }

    private static int count;
    private static void check(boolean b){if(!b)throw new AssertionError("case "+count);count++;}
    public static void main(String[] args) throws Exception {
        Path tmp=Files.createTempDirectory("vantuz-theme-only-"), cfg=tmp.resolve("vantuz.json");
        try{
            VantuzClient.MODULES=new ModuleManager();
            Probe probe = new Probe();
            VantuzClient.MODULES.all().add(probe);
            VantuzClient.MODULES.all().add(new com.he.vantuz.module.misc.Panic());
            ConfigManager first=new ConfigManager(tmp);
            String old="""
               {"gui":{"tab":"HUD","category":"RENDER","futureGui":true},"panels":{"example":[31,15]},"hudDefaultsOff":true,
                "theme":{"preset":"OCEAN","accent":-16777216,"uiScale":1.2,"opacity":0.83,"sounds":false,"existingKey":"untouched","glass":{"futureOptics":7}},
                "unrelated":{"array":[true,null,"я"],"other":41},
                "activeProfile":"deleted-profile",
                "modules":{"Fixture":{"enabled":false,"futureField":42,"settings":{"ProbeFlag":false,"futureSetting":"keep"}}, "Panic":{"enabled":false,"resume":["Fixture"],"settings":{}}, "Profiles":{"enabled":false,"settings":{"Profile":"deleted-profile"}}}}
               """;
            Files.writeString(cfg,old); first.load();
            check(Theme.ACCENT==0xff000000);check(Theme.preset==Theme.Preset.OCEAN);check(!Theme.sounds);
            check(Math.abs(Theme.opacity-.83)<.001);check(Math.abs(Theme.uiScale-1.2)<.001);
            check(first.guiTab().equals("HUD"));check(first.panelPositions.get("example")[0]==31);
            check(LiquidAppearance.snapshot().material()==LiquidAppearance.Material.LIQUID);
            LiquidAppearance.set(LiquidAppearance.preset(LiquidAppearance.Material.FROST).withRow(4,0));
            LiquidAppearance.setLight(2);Theme.setAccent(0xff010203);LiquidAppearance.remember(Theme.ACCENT);
            check(first.saveAppearance());
            JsonObject before=JsonParser.parseString(old).getAsJsonObject(), after=JsonParser.parseString(Files.readString(cfg)).getAsJsonObject();
            check(after.getAsJsonObject("theme").get("existingKey").getAsString().equals("untouched"));
            before.remove("theme");after.remove("theme");check(after.equals(before));
            LiquidAppearance.read(null);Theme.setPreset(Theme.Preset.MINT);
            ConfigManager restart=new ConfigManager(tmp);restart.load();
            check(Theme.ACCENT==0xff010203);check(LiquidAppearance.snapshot().material()==LiquidAppearance.Material.FROST);
            check(LiquidAppearance.snapshot().animationMs()==0);check(LiquidAppearance.light()==2);check(LiquidAppearance.savedCount()==1);
            probe.flag.set(true);
            restart.setGuiSelection("MODULES","MISC");
            restart.save(); // ClickGUI.close equivalents: explicit appearance save, then ordinary save
            var merged=JsonParser.parseString(Files.readString(cfg)).getAsJsonObject();
            check(merged.get("unrelated").equals(before.get("unrelated")));
            check(merged.getAsJsonObject("theme").get("existingKey").getAsString().equals("untouched"));
            check(merged.getAsJsonObject("theme").getAsJsonObject("glass").get("futureOptics").getAsInt()==7);
            check(merged.getAsJsonObject("gui").get("futureGui").getAsBoolean());
            check(merged.getAsJsonObject("gui").get("tab").getAsString().equals("MODULES"));
            var mods=merged.getAsJsonObject("modules");var savedProbe=mods.getAsJsonObject("Fixture");
            check(savedProbe.get("futureField").getAsInt()==42);
            check(savedProbe.getAsJsonObject("settings").get("futureSetting").getAsString().equals("keep"));
            check(savedProbe.getAsJsonObject("settings").get("ProbeFlag").getAsBoolean());
            check(!mods.has("Profiles"));check(!mods.getAsJsonObject("Panic").has("resume"));
            check(merged.get("activeProfile").getAsString().isBlank());
            // Damaged individual appearance keys must not stop loading unrelated panels/preferences.
            Files.writeString(cfg,old.replace("-16777216","{}").replace("1.2","[]").replace("0.83","1e999"));
            restart.load();check(Theme.ACCENT==(0xff000000|Theme.Preset.OCEAN.accent));check(Theme.uiScale==1f);check(Float.isFinite(Theme.opacity));check(restart.guiTab().equals("HUD"));check(!Theme.sounds);
            for(String broken : new String[]{"{broken", "[]","{}", "{unquoted:123}", "{\"theme\":{}} {}"}){
                if(broken.equals("{}"))continue; // a valid minimal object may be updated
                Files.writeString(cfg,broken);check(!restart.saveAppearance());check(Files.readString(cfg).equals(broken));
                restart.save();check(Files.readString(cfg).equals(broken));
            }
            try(var entries=Files.list(tmp)){check(entries.count()==1);}
        }finally{Files.deleteIfExists(cfg);Files.deleteIfExists(tmp);}
        System.out.println("PASS LiquidThemePersistenceCheck: "+count+" assertions");
    }
}
