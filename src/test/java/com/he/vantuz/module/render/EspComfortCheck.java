package com.he.vantuz.module.render;

import com.he.vantuz.module.Module;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.ColorSetting;
import com.he.vantuz.setting.NumberSetting;
import com.he.vantuz.setting.Setting;
import com.he.vantuz.util.EspStyle;
import net.minecraft.client.render.DrawStyle;

/** Isolated JavaExec: ESP defaults (old keys kept) and the pure fill/outline/range/filter rules. */
public final class EspComfortCheck {
    private EspComfortCheck() {
    }

    public static void main(String[] args) {
        defaults();
        styleMath();
        tracersRules();
        playerRules();
        storageTypes();
        System.out.println("EspComfortCheck: all scenarios passed");
    }

    private static void defaults() {
        PlayerESP player = new PlayerESP();
        number(player, "Range", 64, 0, 256);
        number(player, "Fill", 25, 0, 100);
        number(player, "Line Width", 2.0, 0.5, 5.0);
        bool(player, "Through Walls", true);
        bool(player, "Invisible", true);
        color(player, "Invisible Color", 0xFFFF33FF);
        bool(player, "Only Enemies", false);
        // Old names and defaults must survive the comfort update.
        number(player, "StrikeRange", 3.0, 1.0, 6.0);
        bool(player, "Box", true);
        bool(player, "Outline", true);
        bool(player, "RangeTint", true);
        bool(player, "Rainbow", false);
        bool(player, "ItemPanel", true);
        color(player, "EnemyColor", 0xFFFF3333);
        color(player, "FriendColor", 0xFF33FFFF);
        bool(player, "ItemArmor", true);
        bool(player, "ItemOffhand", true);
        bool(player, "ItemEnchantments", true);
        number(player, "ItemHudScale", 100, 70, 150);

        ChestESP chest = new ChestESP();
        number(chest, "Range", 48, 0, 128);
        bool(chest, "Chests", true);
        bool(chest, "Barrels", true);
        bool(chest, "Shulkers", true);
        bool(chest, "Items", false);
        color(chest, "Color", 0x60FFAA00);
        number(chest, "Fill", 25, 0, 100);
        number(chest, "Line Width", 2.0, 0.5, 5.0);
        bool(chest, "Through Walls", true);
        bool(chest, "Outline", true);

        StorageESP storage = new StorageESP();
        number(storage, "Range", 48, 0, 128);
        bool(storage, "Hoppers", true);
        bool(storage, "Furnaces", true);
        bool(storage, "Dispensers", true);
        bool(storage, "Droppers", true);
        color(storage, "Color", 0x60AA55FF);
        number(storage, "Fill", 25, 0, 100);
        number(storage, "Line Width", 2.0, 0.5, 5.0);
        bool(storage, "Through Walls", true);
        bool(storage, "Outline", true);

        Tracers tracers = new Tracers();
        number(tracers, "Range", 96, 0, 256);
        number(tracers, "Radius", 60, 24, 160);
        color(tracers, "Color", 0xFFFF5555);
        bool(tracers, "Only Offscreen", false);
        bool(tracers, "Invisible", true);
        color(tracers, "Invisible Color", 0xFFFF33FF);
        color(tracers, "Friend Color", 0xFF33FFFF);
        number(tracers, "Size", 1.0, 0.5, 3.0);
        System.out.println("EspComfortCheck: setting defaults (old keys kept)");
    }

    private static void styleMath() {
        check(EspStyle.fillAlpha(0) == 0 && EspStyle.fillAlpha(25) == 64
                && EspStyle.fillAlpha(100) == 255, "fill alpha 0/25/100");
        check(EspStyle.fillAlpha(-1) == 0 && EspStyle.fillAlpha(150) == 255, "fill alpha clamped");
        int base = 0xFFFF3355;
        check(EspStyle.fillColor(base, 25) == 0x40FF3355, "fill RGB + alpha overrides base alpha");
        check(EspStyle.fillColor(0xFF33AAFF, 0) == 0x0033AAFF, "0 % keeps zero alpha");

        DrawStyle both = EspStyle.style(base, 2.5, 25, true);
        check(both != null && both.hasStroke() && both.hasFill(), "outline + fill");
        check(both.stroke(1.0f) == base, "stroke is the base color");
        check(both.strokeWidth() == 2.5f, "stroke width");
        check(both.fill(1.0f) == 0x40FF3355, "fill is alpha(Fill) + RGB(base)");

        DrawStyle outlineOnly = EspStyle.style(base, 2.0, 0, true);
        check(outlineOnly != null && outlineOnly.hasStroke() && !outlineOnly.hasFill(), "Fill 0 -> outline only");
        DrawStyle fillOnly = EspStyle.style(base, 2.0, 50, false);
        check(fillOnly != null && !fillOnly.hasStroke() && fillOnly.hasFill(), "Outline off -> fill only");
        check(fillOnly.fill(1.0f) == EspStyle.fillColor(base, 50), "fill-only color");
        check(EspStyle.style(base, 2.0, 0, false) == null, "nothing to draw -> null");

        check(EspStyle.withinRange(100.0, 10.0) && EspStyle.withinRange(100.0, 0.0)
                && EspStyle.withinRange(1.0E9, 0.0), "Range 0 means unlimited");
        check(!EspStyle.withinRange(101.0, 10.0), "outside Range");
        check(EspStyle.effectiveRange(48) == 48.0
                && EspStyle.effectiveRange(0) == EspStyle.UNLIMITED_RANGE, "effective scan Range");
        System.out.println("EspComfortCheck: fill/outline/range math");
    }

    private static void tracersRules() {
        check(Tracers.drawsArrow(true, false, true, false, false, 25.0, 32.0), "baseline arrow");
        check(!Tracers.drawsArrow(false, false, true, false, false, 25.0, 32.0), "module off");
        check(!Tracers.drawsArrow(true, true, false, false, false, 25.0, 32.0), "invisible hidden");
        check(Tracers.drawsArrow(true, true, true, false, false, 25.0, 32.0), "invisible shown");
        check(!Tracers.drawsArrow(true, false, true, true, true, 25.0, 32.0), "Only Offscreen hides on-screen");
        check(Tracers.drawsArrow(true, false, true, true, false, 25.0, 32.0), "Only Offscreen keeps off-screen");
        check(!Tracers.drawsArrow(true, false, true, false, false, 10000.0, 96.0), "beyond Range");
        check(Tracers.drawsArrow(true, false, true, false, false, 1.0E9, 0.0), "Range 0 unlimited");
        check(Tracers.arrowColor(true, true, 0xFFFF5555, 0xFFFF33FF, 0xFF33FFFF) == 0xFFFF33FF,
                "Invisible Color beats Friend Color");
        check(Tracers.arrowColor(false, true, 0xFFFF5555, 0xFFFF33FF, 0xFF33FFFF) == 0xFF33FFFF,
                "Friend Color for friends");
        check(Tracers.arrowColor(false, false, 0xFFFF5555, 0xFFFF33FF, 0xFF33FFFF) == 0xFFFF5555,
                "regular Color for other players");
        System.out.println("EspComfortCheck: Tracers colour/visibility gates");
    }

    private static void playerRules() {
        check(PlayerESP.targetsPlayer(true, false, true, false, false), "baseline player");
        check(!PlayerESP.targetsPlayer(false, false, true, false, false), "module off");
        check(!PlayerESP.targetsPlayer(true, true, false, false, false), "Invisible off hides hidden player");
        check(PlayerESP.targetsPlayer(true, true, true, false, false), "Invisible on shows hidden player");
        check(!PlayerESP.targetsPlayer(true, false, true, true, true), "Only Enemies hides friend");
        check(PlayerESP.targetsPlayer(true, false, true, true, false), "Only Enemies off shows friend");
        check(!PlayerESP.targetsPlayer(true, true, true, true, true), "invisible friend with Only Enemies is hidden");
        System.out.println("EspComfortCheck: PlayerESP Invisible/Only Enemies gates");
    }

    private static void storageTypes() {
        check(StorageESP.accepted(true, false, false, false, true, true, true, true), "hopper on");
        check(!StorageESP.accepted(true, false, false, false, false, true, true, true), "hopper off");
        check(StorageESP.accepted(false, true, false, false, true, true, true, true), "furnace on");
        check(!StorageESP.accepted(false, true, false, false, true, false, true, true), "furnace off");
        check(StorageESP.accepted(false, false, true, false, false, false, true, false), "dispenser on");
        check(!StorageESP.accepted(false, false, true, false, false, false, false, true), "dispenser off");
        // A dropper also matches DispenserBlockEntity: its own switch must win.
        check(!StorageESP.accepted(false, false, true, true, false, false, true, false),
                "dropper is not shown by Dispensers");
        check(StorageESP.accepted(false, false, true, true, false, false, true, true),
                "dropper shown together with dispensers");
        check(StorageESP.accepted(false, false, true, true, false, false, false, true),
                "dropper shown with Dispensers off");
        check(!StorageESP.accepted(false, false, true, true, false, false, false, false),
                "dropper off");
        System.out.println("EspComfortCheck: StorageESP type switches (dropper subclass excluded)");
    }

    private static void number(Module module, String name, double expected, double min, double max) {
        Setting<?> setting = module.settings.get(name);
        check(setting instanceof NumberSetting, name + " is a NumberSetting");
        NumberSetting number = (NumberSetting) setting;
        check(Math.abs(number.get() - expected) < 1.0E-9, name + " default " + expected);
        check(number.min == min && number.max == max, name + " bounds " + min + ".." + max);
    }

    private static void bool(Module module, String name, boolean expected) {
        Setting<?> setting = module.settings.get(name);
        check(setting instanceof BoolSetting, name + " is a BoolSetting");
        check(((BoolSetting) setting).get() == expected, name + " default " + expected);
    }

    private static void color(Module module, String name, int expected) {
        Setting<?> setting = module.settings.get(name);
        check(setting instanceof ColorSetting, name + " is a ColorSetting");
        check(((ColorSetting) setting).get() == expected, name + " default");
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new AssertionError("EspComfortCheck failed: " + what);
        }
    }
}
