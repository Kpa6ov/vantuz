package com.he.vantuz.mixin;

import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ClientPlayerEntity.class)
public interface ClientPlayerEntityInvoker {
    @Invoker("getActiveItemSpeedMultiplier")
    float vantuz$getActiveItemSpeedMultiplier();

    @Invoker("isBlockedFromSprinting")
    boolean vantuz$isBlockedFromSprinting();

    @Invoker("canSprint")
    boolean vantuz$canSprint(boolean allowTouchingWater);
}
