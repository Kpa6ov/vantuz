package com.he.vantuz.mixin;

import net.minecraft.client.input.Input;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Vanilla rebuilds both fields in KeyboardInput.tick; modules need to edit them in place. */
@Mixin(Input.class)
public interface InputAccessor {
    @Accessor("playerInput")
    void vantuz$setPlayerInput(PlayerInput input);

    @Accessor("movementVector")
    void vantuz$setMovementVector(Vec2f movement);
}
