package com.he.vantuz.mixin;

import com.he.vantuz.module.world.XRay;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.chunk.SectionBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SectionBuilder.class)
public class SectionBuilderMixin {
    /**
     * Section occlusion data is built from isOpaqueFullCube. With XRay on, hidden
     * stone must not mark a section closed or whole chunks behind it get culled.
     * This is scoped to the mesh builder, so pathfinding, explosions and lighting
     * still see the real block opacity.
     */
    @Redirect(method = "build", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/block/BlockState;isOpaqueFullCube()Z"))
    private boolean vantuz$xrayOcclusion(BlockState state) {
        XRay xray = XRay.INSTANCE;
        if (xray != null && xray.isActive()) {
            return false;
        }
        return state.isOpaqueFullCube();
    }
}
