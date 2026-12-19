package com.he.vantuz.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftClient.class)
public interface MinecraftClientAccessor {
    @Accessor("itemUseCooldown")
    void vantuz$setItemUseCooldown(int value);

    /** Raw camera field: setCameraEntity is cancelled for background sessions. */
    @Accessor("cameraEntity")
    void vantuz$setCamera(Entity entity);
}
