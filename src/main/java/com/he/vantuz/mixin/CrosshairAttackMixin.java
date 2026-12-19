package com.he.vantuz.mixin;

import com.he.vantuz.module.render.Crosshair;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class CrosshairAttackMixin {
    /** Observation only. This is not a hit until the server confirms the exact victim. */
    @Inject(method = "attackEntity", at = @At("RETURN"))
    private void vantuz$crosshairAttempt(PlayerEntity player, Entity target, CallbackInfo info) {
        com.he.vantuz.statistics.Statistics.attempt(player, target);
        Crosshair module = Crosshair.active();
        if (module != null) module.attempt(player, target);
    }
}
