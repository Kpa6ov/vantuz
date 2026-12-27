package com.he.vantuz.module.movement;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.multi.MultiSessionManager;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.NumberSetting;
import net.minecraft.util.PlayerInput;

public class Sprint extends Module {
    private final BoolSetting allDirections = add(new BoolSetting("AllDirections", false));
    private final NumberSetting foodThreshold = add(new NumberSetting("FoodThreshold", 6, 0, 20, 1));

    public Sprint() {
        super("Sprint", "Keeps you sprinting", Category.MOVEMENT);
    }

    /**
     * Pure enable rule, also covered by SprintCheck.
     * Vanilla only starts a sprint from {@code input.playerInput.sprint()}, so the
     * module feeds that field instead of calling {@code setSprinting} after the tick.
     */
    public static boolean wantsSprint(boolean enabled, boolean allDirections,
                                      boolean forward, boolean backward, boolean left, boolean right,
                                      float food, double threshold) {
        if (!enabled) {
            return false;
        }
        boolean moving = allDirections ? forward || backward || left || right : forward;
        return moving && food > threshold;
    }

    /** Live query used by KeyboardInputMixin and the all-directions tick hook. */
    public boolean shouldForce(PlayerInput input, float food) {
        return isEnabled() && !MultiSessionManager.isBackground()
                && wantsSprint(true, allDirections.get(),
                input.forward(), input.backward(), input.left(), input.right(),
                food, foodThreshold.get());
    }

    public boolean usesAllDirections() {
        return allDirections.get();
    }
}
