package com.he.vantuz.mixin;

import com.he.vantuz.module.world.XRay;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractBlock.AbstractBlockState.class)
public class AbstractBlockStateMixin {
    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void vantuz$renderType(CallbackInfoReturnable<BlockRenderType> info) {
        XRay xray = XRay.INSTANCE;
        if (xray == null || !xray.isEnabled()) {
            return;
        }
        AbstractBlock.AbstractBlockState state = (AbstractBlock.AbstractBlockState) (Object) this;
        if (!xray.isVisible(state.getBlock())) {
            info.setReturnValue(BlockRenderType.INVISIBLE);
        }
    }

    @Inject(method = "isOpaque", at = @At("HEAD"), cancellable = true)
    private void vantuz$opaque(CallbackInfoReturnable<Boolean> info) {
        XRay xray = XRay.INSTANCE;
        if (xray != null && xray.isEnabled()) {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "isOpaqueFullCube", at = @At("HEAD"), cancellable = true)
    private void vantuz$opaqueFullCube(CallbackInfoReturnable<Boolean> info) {
        XRay xray = XRay.INSTANCE;
        if (xray != null && xray.isEnabled()) {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "isSideInvisible", at = @At("HEAD"), cancellable = true)
    private void vantuz$sideInvisible(BlockState state, Direction direction,
                                           CallbackInfoReturnable<Boolean> info) {
        XRay xray = XRay.INSTANCE;
        if (xray != null && xray.isEnabled()) {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "getCullingFace", at = @At("HEAD"), cancellable = true)
    private void vantuz$cullingFace(Direction direction, CallbackInfoReturnable<VoxelShape> info) {
        XRay xray = XRay.INSTANCE;
        if (xray != null && xray.isEnabled()) {
            info.setReturnValue(VoxelShapes.empty());
        }
    }
}
