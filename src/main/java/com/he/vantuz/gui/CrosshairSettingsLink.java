package com.he.vantuz.gui;

import com.he.vantuz.setting.TextSetting;
import net.minecraft.client.MinecraftClient;

/** Render module card action. It is not a serialized setting. */
final class CrosshairSettingsLink extends TextSetting {
    CrosshairSettingsLink() {
        super("Редактор прицела", "Открыть ›");
    }

    static boolean open(MinecraftClient client) {
        if (client == null) return false;
        client.setScreen(new CrosshairEditorScreen(client.currentScreen));
        return true;
    }
}
