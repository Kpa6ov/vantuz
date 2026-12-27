package com.he.vantuz.mixin;

import com.he.vantuz.module.world.XRay;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The only state override XRay needs: hide blocks that are not on the list.
 * Selected blocks keep their vanilla render type, opacity, culling shape and
 * lighting; the chunk builder skips INVISIBLE states entirely.
 */
@Mixin(AbstractBlock.AbstractBlockState.class)
public class AbstractBlockStateMixin {
    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void vantuz$renderType(CallbackInfoReturnable<BlockRenderType> info) {
        XRay xray = XRay.INSTANCE;
        if (xray == null || !xray.isActive()) {
            return;
        }
        AbstractBlock.AbstractBlockState state = (AbstractBlock.AbstractBlockState) (Object) this;
        if (!xray.isVisible(state.getBlock())) {
            info.setReturnValue(BlockRenderType.INVISIBLE);
        }
    }
}
