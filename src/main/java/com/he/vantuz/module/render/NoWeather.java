package com.he.vantuz.module.render;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;

/** Forces clear weather on the client: no rain sound, no darkened sky, no fog. */
public class NoWeather extends Module {
    private static NoWeather INSTANCE;

    public NoWeather() {
        super("NoWeather", "Hides rain and thunder on the client", Category.RENDER);
        INSTANCE = this;
    }

    public static boolean active() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }
}
