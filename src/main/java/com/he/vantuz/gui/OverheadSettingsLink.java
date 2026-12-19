package com.he.vantuz.gui;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.extras.Nametags;
import com.he.vantuz.module.render.PlayerESP;
import com.he.vantuz.setting.TextSetting;
import net.minecraft.client.MinecraftClient;

/** A ClickGUI-only row, never registered as a persisted module setting. */
final class OverheadSettingsLink extends TextSetting {
    OverheadSettingsLink() {
        super("Оформление HUD", "Открыть ›");
    }

    static boolean open(MinecraftClient client) {
        if (client == null || VantuzClient.MODULES == null) return false;
        PlayerESP esp = VantuzClient.MODULES.get(PlayerESP.class);
        Nametags names = VantuzClient.MODULES.get(Nametags.class);
        if (esp == null || names == null) return false;
        client.setScreen(new OverheadSettingsScreen(client.currentScreen, esp, names));
        return true;
    }
}
