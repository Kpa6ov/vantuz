package com.he.vantuz.mixin;

import com.he.vantuz.module.render.Freecam;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class EntityLookMixin {
    /** Mouse look turns the Freecam camera instead of the frozen body. */
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void vantuz$freecamLook(double deltaX, double deltaY, CallbackInfo info) {
        Freecam freecam = Freecam.INSTANCE;
        if (freecam != null && freecam.controlsLook((Entity) (Object) this)) {
            freecam.addLook(deltaX, deltaY);
            info.cancel();
        }
    }
}
