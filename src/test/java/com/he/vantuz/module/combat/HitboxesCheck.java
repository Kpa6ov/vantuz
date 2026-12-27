package com.he.vantuz.module.combat;

import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.ColorSetting;
import com.he.vantuz.setting.NumberSetting;
import com.he.vantuz.setting.Setting;

/** Isolated JavaExec: the pure Hitboxes rules, without a running client. */
public final class HitboxesCheck {
    private static final double RANGE = 32.0;
    private static final double IN_RANGE = 25.0;   // squared distance, 5 blocks
    private static final double OUT_OF_RANGE = 1089.0; // squared distance, 33 blocks

    private HitboxesCheck() {
    }

    public static void main(String[] args) {
        defaults();
        targetTypes();
        ranges();
        boundsAndExpand();
        attackMargin();
        esp();
        System.out.println("HitboxesCheck: all scenarios passed");
    }

    /** Old Vantuz112 configs keep Expand, Range, Players, Mobs and Render by name. */
    private static void defaults() {
        Hitboxes module = new Hitboxes();
        number(module, "Expand", 0.3, 0.0, 1.5);
        number(module, "Attack Margin", 0.5, 0.0, 1.0);
        number(module, "Range", 32.0, 0.0, 128.0);
        bool(module, "Players", true);
        bool(module, "Mobs", false);
        bool(module, "Only With Weapon", false);
        bool(module, "Invisible", true);
        bool(module, "Render", true);
        bool(module, "Original Box", true);
        color(module, "Box Color", 0xFFFF3355);
        number(module, "Line Width", 2.5, 0.5, 5.0);
        bool(module, "ESP", true);
        bool(module, "ESP Players Only", true);
        bool(module, "ESP Invisible", true);
        bool(module, "ESP Through Walls", true);
        number(module, "ESP Fill", 25.0, 0.0, 100.0);
        color(module, "ESP Color", 0xFF33AAFF);
        color(module, "ESP Invisible Color", 0xFFFF33FF);
        System.out.println("HitboxesCheck: 18 setting defaults (old keys kept)");
    }

    private static void number(Hitboxes module, String name, double expected, double min, double max) {
        Setting<?> setting = module.settings.get(name);
        check(setting instanceof NumberSetting, name + " is a number setting");
        NumberSetting number = (NumberSetting) setting;
        check(Math.abs(number.get() - expected) < 1.0E-9, name + " default " + expected);
        check(number.min == min && number.max == max, name + " bounds " + min + ".." + max);
    }

    private static void bool(Hitboxes module, String name, boolean expected) {
        Setting<?> setting = module.settings.get(name);
        check(setting instanceof BoolSetting, name + " is a bool setting");
        check(((BoolSetting) setting).get() == expected, name + " default " + expected);
    }

    private static void color(Hitboxes module, String name, int expected) {
        Setting<?> setting = module.settings.get(name);
        check(setting instanceof ColorSetting, name + " is a color setting");
        check(((ColorSetting) setting).get() == expected, name + " default");
    }

    private static void targetTypes() {
        check(Hitboxes.isTargetType(true, false, true, false), "player, Players on");
        check(!Hitboxes.isTargetType(true, false, false, true), "player, Players off");
        check(!Hitboxes.isTargetType(true, false, false, false), "player, all filters off");
        check(Hitboxes.isTargetType(false, true, true, true), "mob, Mobs on");
        check(!Hitboxes.isTargetType(false, true, true, false), "mob, Mobs off");
        check(!Hitboxes.isTargetType(false, false, true, true), "neither player nor mob");
        System.out.println("HitboxesCheck: Players/Mobs filter");
    }

    private static void ranges() {
        check(Hitboxes.withinRange(IN_RANGE, RANGE), "5 blocks within 32");
        check(Hitboxes.withinRange(RANGE * RANGE, RANGE), "exactly at Range");
        check(!Hitboxes.withinRange(OUT_OF_RANGE, RANGE), "33 blocks beyond 32");
        check(Hitboxes.withinRange(1.0E8, 0.0), "Range 0 means unlimited");
        check(Hitboxes.withinRange(1.0E8, -1.0), "negative Range is treated as unlimited");
        System.out.println("HitboxesCheck: distance / Range gate");
    }

    private static void boundsAndExpand() {
        // Enabled, alive, not spectator, player, Players on, visible, no weapon gate.
        check(Hitboxes.targetApplies(true, true, false, true, false, true, false,
                false, true, false, false, IN_RANGE, RANGE), "baseline player bounds");
        check(!Hitboxes.targetApplies(false, true, false, true, false, true, false,
                false, true, false, false, IN_RANGE, RANGE), "module disabled");
        check(!Hitboxes.targetApplies(true, false, false, true, false, true, false,
                false, true, false, false, IN_RANGE, RANGE), "local player dead");
        check(!Hitboxes.targetApplies(true, true, true, true, false, true, false,
                false, true, false, false, IN_RANGE, RANGE), "local player spectator");
        check(!Hitboxes.targetApplies(true, true, false, true, false, false, true,
                false, true, false, false, IN_RANGE, RANGE), "player but Players off");
        check(!Hitboxes.targetApplies(true, true, false, false, true, true, false,
                false, true, false, false, IN_RANGE, RANGE), "mob but Mobs off");
        check(Hitboxes.targetApplies(true, true, false, false, true, true, true,
                false, true, false, false, IN_RANGE, RANGE), "mob with Mobs on");
        check(!Hitboxes.targetApplies(true, true, false, false, false, true, true,
                false, true, false, false, IN_RANGE, RANGE), "third-party living entity is not a target");
        check(!Hitboxes.targetApplies(true, true, false, true, false, true, false,
                true, false, false, false, IN_RANGE, RANGE), "invisible with Invisible off");
        check(Hitboxes.targetApplies(true, true, false, true, false, true, false,
                true, true, false, false, IN_RANGE, RANGE), "invisible with Invisible on");
        check(!Hitboxes.targetApplies(true, true, false, true, false, true, false,
                false, true, true, false, IN_RANGE, RANGE), "Only With Weapon, empty hand");
        check(Hitboxes.targetApplies(true, true, false, true, false, true, false,
                false, true, true, true, IN_RANGE, RANGE), "Only With Weapon, holding ATTACK_RANGE item");
        check(!Hitboxes.targetApplies(true, true, false, true, false, true, false,
                false, true, false, false, OUT_OF_RANGE, RANGE), "target beyond Range");
        check(Hitboxes.targetApplies(true, true, false, true, false, true, false,
                false, true, false, false, 1.0E8, 0.0), "Range 0 disables the distance gate");

        // Expand (targeting margin) needs a positive value on top of the bounds gate.
        check(!Hitboxes.expandApplies(true, true, false, true, false, true, false,
                false, true, false, false, IN_RANGE, RANGE, 0.0), "Expand 0 adds no margin");
        check(Hitboxes.expandApplies(true, true, false, true, false, true, false,
                false, true, false, false, IN_RANGE, RANGE, 0.05), "Expand 0.05");
        check(!Hitboxes.expandApplies(true, true, false, true, false, true, false,
                false, true, true, false, IN_RANGE, RANGE, 0.3), "Expand with Only With Weapon, empty hand");
        check(!Hitboxes.expandApplies(true, true, false, true, false, true, false,
                false, true, false, false, OUT_OF_RANGE, RANGE, 0.3), "Expand target beyond Range");
        System.out.println("HitboxesCheck: target/bounds/Expand applicability");
    }

    private static void attackMargin() {
        check(Hitboxes.attackMarginApplies(true, true, false, false, false, 0.5), "default Attack Margin");
        check(!Hitboxes.attackMarginApplies(false, true, false, false, false, 0.5), "module disabled");
        check(!Hitboxes.attackMarginApplies(true, false, false, false, false, 0.5), "local player dead");
        check(!Hitboxes.attackMarginApplies(true, true, true, false, false, 0.5), "local player spectator");
        check(!Hitboxes.attackMarginApplies(true, true, false, false, false, 0.0), "margin 0");
        check(!Hitboxes.attackMarginApplies(true, true, false, false, false, -0.1), "negative margin");
        check(!Hitboxes.attackMarginApplies(true, true, false, true, false, 0.5), "Only With Weapon, empty hand");
        check(Hitboxes.attackMarginApplies(true, true, false, true, true, 0.5), "Only With Weapon, holding weapon");
        // No distance or target arguments: Attack Margin is global by design.
        check(Hitboxes.attackMarginApplies(true, true, false, false, false, 1.0), "Attack Margin is global");
        System.out.println("HitboxesCheck: Attack Margin guards (global, weapon-only optional)");
    }

    private static void esp() {
        check(Hitboxes.espApplies(true, true, true, true, false, true, IN_RANGE, RANGE), "ESP player on");
        check(!Hitboxes.espApplies(false, true, true, true, false, true, IN_RANGE, RANGE), "module disabled");
        check(!Hitboxes.espApplies(true, false, true, true, false, true, IN_RANGE, RANGE), "ESP off");
        check(!Hitboxes.espApplies(true, true, true, false, false, true, IN_RANGE, RANGE),
                "ESP Players Only with a non-player");
        check(Hitboxes.espApplies(true, true, false, false, false, true, IN_RANGE, RANGE),
                "ESP Players Only off shows other entities");
        check(!Hitboxes.espApplies(true, true, true, true, true, false, IN_RANGE, RANGE),
                "invisible ESP with ESP Invisible off");
        check(Hitboxes.espApplies(true, true, true, true, true, true, IN_RANGE, RANGE),
                "invisible ESP with ESP Invisible on");
        check(!Hitboxes.espApplies(true, true, true, true, false, true, OUT_OF_RANGE, RANGE),
                "ESP beyond Range");
        check(Hitboxes.espApplies(true, true, true, true, false, true, 1.0E8, 0.0),
                "ESP with Range 0 (unlimited)");
        System.out.println("HitboxesCheck: ESP filter/invisible/Range");
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new AssertionError("HitboxesCheck failed: " + what);
        }
    }
}
