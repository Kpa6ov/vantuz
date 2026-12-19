package com.he.vantuz.module.movement;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.setting.NumberSetting;
import com.he.vantuz.util.PlayerUtil;
import net.minecraft.util.math.Vec3d;

public class Spider extends Module {
    private final NumberSetting climbSpeed = add(new NumberSetting("ClimbSpeed", 0.18, 0.05, 0.4, 0.01));

    public Spider() {
        super("Spider", "Climbs walls", Category.MOVEMENT);
    }

    @Override
    public void onTick() {
        if (mc.player == null) {
            return;
        }
        if (!mc.player.horizontalCollision || !PlayerUtil.isMoving()) {
            return;
        }
        Vec3d velocity = mc.player.getVelocity();
        mc.player.setVelocity(velocity.x, climbSpeed.get(), velocity.z);
    }
}
