package com.he.vantuz.mixin;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.combat.CrystalAura;
import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientWorld.class)
public abstract class AnchorUpdateMixin {
    @Inject(method = "processPendingUpdate", at = @At("RETURN"))
    private void vantuz$confirmed(BlockPos pos, BlockState state, Vec3d playerPos, CallbackInfo ci) {
        if (VantuzClient.MODULES == null) return;
        CrystalAura aura = VantuzClient.MODULES.get(CrystalAura.class);
        if (aura != null && aura.isEnabled()) aura.anchorConfirmed((ClientWorld)(Object)this, pos, state);
    }
}
