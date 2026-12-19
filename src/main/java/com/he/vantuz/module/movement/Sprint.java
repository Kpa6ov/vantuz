package com.he.vantuz.module.movement;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.NumberSetting;
import com.he.vantuz.util.PlayerUtil;

public class Sprint extends Module {
    private final BoolSetting allDirections = add(new BoolSetting("AllDirections", false));
    private final NumberSetting foodThreshold = add(new NumberSetting("FoodThreshold", 6, 0, 20, 1));

    public Sprint() {
        super("Sprint", "Keeps you sprinting", Category.MOVEMENT);
    }

    @Override
    public void onTick() {
        if (mc.player == null) {
            return;
        }
        boolean moving = allDirections.get() ? PlayerUtil.isMoving() : mc.options.forwardKey.isPressed();
        if (moving && mc.player.getHungerManager().getFoodLevel() > foodThreshold.get()) {
            mc.player.setSprinting(true);
        }
    }
}
