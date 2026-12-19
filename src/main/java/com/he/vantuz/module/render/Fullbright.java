package com.he.vantuz.module.render;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.setting.NumberSetting;

public class Fullbright extends Module {
    public static Fullbright INSTANCE;

    private final NumberSetting gamma = add(new NumberSetting("Gamma", 15, 1, 15, 1));

    public Fullbright() {
        super("Fullbright", "Raises gamma for full visibility", Category.RENDER);
        INSTANCE = this;
    }

    /** Read by LightmapTextureManagerMixin; the vanilla option is never modified. */
    public double gammaValue() {
        return gamma.get();
    }
}
