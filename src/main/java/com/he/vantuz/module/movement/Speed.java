package com.he.vantuz.module.movement;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.setting.NumberSetting;
import com.he.vantuz.util.PlayerUtil;
import com.he.vantuz.util.TimerUtil;
import net.minecraft.util.math.Vec3d;

public class Speed extends Module {
    private final NumberSetting multiplier = add(new NumberSetting("Multiplier", 1.3, 0.5, 3.0, 0.1));
    private final NumberSetting delay = add(new NumberSetting("Delay", 0, 0, 500, 10));

    private final TimerUtil timer = new TimerUtil();

    public Speed() {
        super("Speed", "Increases ground movement speed", Category.MOVEMENT);
    }

    @Override
    public void onTick() {
        if (mc.player == null) {
            return;
        }
        if (!PlayerUtil.isMoving() || !mc.player.isOnGround() || !timer.hasElapsed(delay.get().longValue())) {
            return;
        }
        Vec3d velocity = mc.player.getVelocity();
        mc.player.setVelocity(velocity.x * multiplier.get(), velocity.y, velocity.z * multiplier.get());
    }
}
