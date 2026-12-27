package com.he.vantuz.mixin;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.movement.Sprint;
import com.he.vantuz.module.render.Freecam;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public class KeyboardInputMixin {
    /**
     * Vanilla reads the keys once per tick here and then decides sprint from this
     * PlayerInput. Editing it after the vanilla pass is what makes Sprint work and
     * what keeps the body from walking while Freecam flies the camera.
     */
    @Inject(method = "tick", at = @At("RETURN"))
    private void vantuz$afterKeyboardTick(CallbackInfo info) {
        Input self = (Input) (Object) this;
        InputAccessor access = (InputAccessor) (Object) this;

        Freecam freecam = Freecam.INSTANCE;
        if (freecam != null && freecam.suppressesPlayerInput()) {
            access.vantuz$setPlayerInput(PlayerInput.DEFAULT);
            access.vantuz$setMovementVector(Vec2f.ZERO);
            return;
        }

        if (VantuzClient.MODULES == null) {
            return;
        }
        Sprint sprint = VantuzClient.MODULES.get(Sprint.class);
        if (sprint == null || !sprint.isEnabled()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return;
        }
        PlayerInput input = self.playerInput;
        if (sprint.shouldForce(input, client.player.getHungerManager().getFoodLevel())) {
            access.vantuz$setPlayerInput(new PlayerInput(input.forward(), input.backward(),
                    input.left(), input.right(), input.jump(), input.sneak(), true));
        }
    }
}
