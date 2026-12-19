package com.he.vantuz.mixin;

import com.he.vantuz.module.movement.NoFall;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerMoveC2SPacket.class)
public class PlayerMoveC2SPacketMixin {
    @Inject(method = "isOnGround", at = @At("HEAD"), cancellable = true)
    private void vantuz$onGround(CallbackInfoReturnable<Boolean> info) {
        if (NoFall.spoofing) {
            info.setReturnValue(true);
        }
    }
}
