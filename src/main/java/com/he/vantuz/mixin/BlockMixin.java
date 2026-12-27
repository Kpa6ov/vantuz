package com.he.vantuz.mixin;

import com.he.vantuz.module.world.XRay;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Block.class)
public class BlockMixin {
    /**
     * Vanilla hides a face when the neighbouring block is a full cube. In XRay the
     * neighbours are not drawn, so only the selected block is forced to keep all
     * its faces. Every other block keeps the vanilla culling path untouched.
     */
    @Inject(method = "shouldDrawSide", at = @At("HEAD"), cancellable = true)
    private static void vantuz$xrayFaces(BlockState state, BlockState otherState, Direction side,
                                         CallbackInfoReturnable<Boolean> info) {
        XRay xray = XRay.INSTANCE;
        if (xray != null && xray.drawsFullFaces(state)) {
            info.setReturnValue(true);
        }
    }
}
