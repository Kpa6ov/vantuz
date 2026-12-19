package com.he.vantuz.module.misc;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import net.minecraft.client.gui.screen.DeathScreen;

public class AutoRespawn extends Module {
    public AutoRespawn() {
        super("AutoRespawn", "Respawns immediately on death", Category.MISC);
    }

    @Override
    public void onTick() {
        if (mc.player == null || !(mc.currentScreen instanceof DeathScreen)) {
            return;
        }
        mc.player.requestRespawn();
        mc.setScreen(null);
    }
}
