package com.he.vantuz.mixin;

import com.he.vantuz.module.extras.NoSlow;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientPlayerEntity.class)
public class ClientPlayerEntityMixin {
    /** The only place vanilla applies the "using item" walk slowdown. */
    @Redirect(method = "applyMovementSpeedFactors",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/network/ClientPlayerEntity;getActiveItemSpeedMultiplier()F"))
    private float vantuz$noSlow(ClientPlayerEntity player) {
        if (NoSlow.appliesTo(player)) {
            return 1.0f;
        }
        return ((ClientPlayerEntityInvoker) player).vantuz$getActiveItemSpeedMultiplier();
    }
}
