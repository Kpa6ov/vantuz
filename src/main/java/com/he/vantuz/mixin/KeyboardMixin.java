package com.he.vantuz.mixin;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.extras.InventoryMove;
import net.minecraft.client.Keyboard;
import net.minecraft.client.input.KeyInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
public class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"))
    private void vantuz$onKey(long window, int action, KeyInput input, CallbackInfo info) {
        if (VantuzClient.MODULES != null) {
            VantuzClient.MODULES.onKey(input.key(), action, input.modifiers());
        }
    }

    /** Vanilla drops key state while a screen is open, so InventoryMove feeds it back. */
    @Inject(method = "onKey", at = @At("HEAD"))
    private void vantuz$inventoryMove(long window, int action, KeyInput input, CallbackInfo info) {
        if (VantuzClient.MODULES == null) {
            return;
        }
        InventoryMove move = VantuzClient.MODULES.get(InventoryMove.class);
        if (move != null && move.isEnabled()) {
            move.onKey(input, action);
        }
    }
}
