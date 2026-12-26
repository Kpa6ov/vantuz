package com.he.vantuz.mixin;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.extras.NoHurtCam;
import com.he.vantuz.util.Projection;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void vantuz$onFrame(RenderTickCounter tickCounter, boolean tick, CallbackInfo info) {
        com.he.vantuz.gui.LiquidSurface.beginFrame(tick);
        if (VantuzClient.MODULES != null) {
            VantuzClient.MODULES.onFrame();
        }
    }

    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    private void vantuz$noHurtCam(MatrixStack matrices, float tickProgress, CallbackInfo info) {
        if (VantuzClient.MODULES == null) {
            return;
        }
        NoHurtCam module = VantuzClient.MODULES.get(NoHurtCam.class);
        if (module != null && module.isEnabled()) {
            info.cancel();
        }
    }

    /** HUD panels need the same FOV the world was drawn with (sprint/underwater included). */
    @Inject(method = "getFov", at = @At("RETURN"))
    private void vantuz$captureFov(Camera camera, float tickProgress, boolean changingFov,
                                        CallbackInfoReturnable<Float> info) {
        if (changingFov) {
            Projection.fov = info.getReturnValue();
        }
    }
}
