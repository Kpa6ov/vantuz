package com.he.vantuz.mixin;

import com.he.vantuz.module.render.Freecam;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.ChunkRenderingDataPreparer;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.chunk.ChunkBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * Vanilla only skips section occlusion culling for spectators whose camera sits
 * inside a full opaque block. A Freecam camera flies through solid terrain the
 * same way, but the player is not a spectator, so the occlusion graph kept
 * hiding whole parts of the loaded world until the camera came closer.
 * While Freecam is active, drop that culling (all other Freecam state stays
 * vanilla), matching the spectator behaviour.
 */
@Mixin(WorldRenderer.class)
public class WorldRendererCullingMixin {
    @Redirect(method = "updateCamera", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/ChunkRenderingDataPreparer;updateSectionOcclusionGraph(ZLnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/Frustum;Ljava/util/List;Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;)V"))
    private void vantuz$freecamNoOcclusion(ChunkRenderingDataPreparer preparer, boolean cullChunks, Camera camera,
                                            Frustum frustum, List<ChunkBuilder.BuiltChunk> builtChunks,
                                            LongOpenHashSet activeSections) {
        Freecam freecam = Freecam.INSTANCE;
        boolean cull = cullChunks && (freecam == null || !freecam.isActive());
        preparer.updateSectionOcclusionGraph(cull, camera, frustum, builtChunks, activeSections);
    }
}
