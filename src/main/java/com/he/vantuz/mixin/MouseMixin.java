package com.he.vantuz.mixin;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.extras.MiddleClickPearl;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public class MouseMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
    private void vantuz$middleClick(long window, MouseInput input, int action, CallbackInfo info) {
        if (action == GLFW.GLFW_PRESS && input.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            com.he.vantuz.module.combat.SpearSwap.onClick();
            return;
        }
        if (action != GLFW.GLFW_PRESS || input.button() != GLFW.GLFW_MOUSE_BUTTON_MIDDLE
                || VantuzClient.MODULES == null) {
            return;
        }
        MiddleClickPearl pearl = VantuzClient.MODULES.get(MiddleClickPearl.class);
        if (pearl != null && pearl.isEnabled() && pearl.onMiddleClick()) {
            info.cancel();
        }
    }
}
