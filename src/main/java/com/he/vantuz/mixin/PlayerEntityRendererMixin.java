package com.he.vantuz.mixin;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.gui.OverheadHud;
import com.he.vantuz.module.extras.Nametags;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.entity.PlayerLikeEntity;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntityRenderer.class)
public class PlayerEntityRendererMixin {
    /** Only hide a vanilla name the live HUD can actually replace. */
    @Inject(method = "hasLabel(Lnet/minecraft/entity/PlayerLikeEntity;D)Z",
            at = @At("HEAD"), cancellable = true)
    private void vantuz$hideVanillaLabel(PlayerLikeEntity entity, double distance,
                                              CallbackInfoReturnable<Boolean> info) {
        if (!(entity instanceof AbstractClientPlayerEntity player) || VantuzClient.MODULES == null) {
            return;
        }
        Nametags nametags = VantuzClient.MODULES.get(Nametags.class);
        if (OverheadHud.replacesVanilla(MinecraftClient.getInstance(), nametags, player)) {
            info.setReturnValue(false);
        }
    }
}
