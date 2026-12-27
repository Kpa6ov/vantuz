package com.he.vantuz.mixin;

import com.he.vantuz.module.world.XRay;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * XRay renders only the listed blocks, so underground they usually sit in total
 * darkness. Gamma alone cannot lift a zero light level to something readable, so
 * listed blocks get the same full-bright light coordinate as emissive blocks.
 * All other blocks and the rest of the renderer keep vanilla lighting.
 */
@Mixin(WorldRenderer.class)
public class XRayLightMixin {
    private static final int FULL_BRIGHT = 15728880; // pack(15, 15)

    @Inject(method = "getLightmapCoordinates(Lnet/minecraft/client/render/WorldRenderer$BrightnessGetter;Lnet/minecraft/world/BlockRenderView;Lnet/minecraft/block/BlockState;Lnet/minecraft/util/math/BlockPos;)I",
            at = @At("HEAD"), cancellable = true)
    private static void vantuz$xrayBright(WorldRenderer.BrightnessGetter brightnessGetter, BlockRenderView world,
                                           BlockState state, BlockPos pos, CallbackInfoReturnable<Integer> info) {
        XRay xray = XRay.INSTANCE;
        if (xray != null && xray.isActive() && xray.isVisible(state.getBlock())) {
            info.setReturnValue(FULL_BRIGHT);
        }
    }
}
