package com.he.vantuz.mixin;

import com.he.vantuz.module.render.Freecam;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin {
    @Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"), cancellable = true)
    private void vantuz$hideFirstPersonHand(float tickProgress, MatrixStack matrices,
                                                 OrderedRenderCommandQueue queue, ClientPlayerEntity player,
                                                 int light, CallbackInfo info) {
        Freecam freecam = Freecam.INSTANCE;
        if (freecam != null && freecam.isEnabled()) {
            info.cancel();
        }
    }
}
