package com.he.vantuz.mixin;

import com.he.vantuz.module.render.Freecam;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPos(Vec3d pos);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    /**
     * Vanilla first places the camera at the (frozen) body, then this replaces the
     * final position/orientation. Doing it in the camera state instead of only in
     * getCameraPos also keeps getBlockPos(), fog, chunk culling and the view matrix
     * consistent with the detached view.
     */
    @Inject(method = "update", at = @At("TAIL"))
    private void vantuz$freecam(World area, Entity focusedEntity, boolean thirdPerson,
                                boolean inverseView, float tickProgress, CallbackInfo info) {
        Freecam freecam = Freecam.INSTANCE;
        if (freecam == null || !freecam.isActive()
                || focusedEntity != MinecraftClient.getInstance().player) {
            return;
        }
        setRotation(freecam.getViewYaw(), freecam.getViewPitch());
        setPos(((Camera) (Object) this).getCameraPos().add(freecam.getOffset()));
    }

    /**
     * The local player model is skipped in first person. Reporting third person
     * while freecam is active makes vanilla render the body at its real position,
     * which is the return point.
     */
    @Inject(method = "isThirdPerson", at = @At("HEAD"), cancellable = true)
    private void vantuz$thirdPerson(CallbackInfoReturnable<Boolean> info) {
        Freecam freecam = Freecam.INSTANCE;
        if (freecam != null && freecam.isActive()) {
            info.setReturnValue(true);
        }
    }
}
