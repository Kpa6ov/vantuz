package com.he.vantuz.module.render;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.ColorSetting;

public class HUD extends Module {
    public final BoolSetting watermark = add(new BoolSetting("Watermark", true));
    public final BoolSetting arrayList = add(new BoolSetting("ArrayList", true));
    public final ColorSetting color = add(new ColorSetting("Color", 0xFF6BD98A));

    public HUD() {
        super("HUD", "Watermark and enabled module list", Category.RENDER);
    }
}
