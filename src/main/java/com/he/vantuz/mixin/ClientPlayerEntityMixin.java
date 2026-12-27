package com.he.vantuz.mixin;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.extras.NoSlow;
import com.he.vantuz.module.movement.Sprint;
import com.he.vantuz.module.render.Freecam;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerEntity.class)
public class ClientPlayerEntityMixin {
    /** The only place vanilla applies the "using item" walk slowdown. */
    @Redirect(method = "applyMovementSpeedFactors",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/network/ClientPlayerEntity;getActiveItemSpeedMultiplier()F"))
    private float vantuz$noSlow(ClientPlayerEntity player) {
        if (NoSlow.appliesTo(player)) {
            return 1.0f;
        }
        return ((ClientPlayerEntityInvoker) player).vantuz$getActiveItemSpeedMultiplier();
    }

    /**
     * Runs after vanilla's sprint start/stop block and after super.tickMovement,
     * but before ClientPlayerEntity.tick sends its packets. Freecam's body freeze
     * must happen here: an END_CLIENT_TICK restore would be too late and the moved
     * position would already be in the movement packet.
     */
    @Inject(method = "tickMovement", at = @At("RETURN"))
    private void vantuz$afterTickMovement(CallbackInfo info) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;

        Freecam freecam = Freecam.INSTANCE;
        if (freecam != null && freecam.isEnabled()) {
            freecam.freeze(player);
        }

        // AllDirections has no forward movement, so vanilla's shouldStopSprinting()
        // clears the flag every tick. Restore it only while the same vanilla
        // restrictions allow a vanilla sprint start (hunger/flying, blindness,
        // item use, sneaking, elytra, water and wall collisions).
        Sprint sprint = VantuzClient.MODULES == null ? null : VantuzClient.MODULES.get(Sprint.class);
        if (sprint == null || !sprint.usesAllDirections()
                || !sprint.shouldForce(player.input.playerInput,
                player.getHungerManager().getFoodLevel())) {
            return;
        }
        ClientPlayerEntityInvoker invoker = (ClientPlayerEntityInvoker) player;
        if (player.hasBlindnessEffect()
                || invoker.vantuz$isBlockedFromSprinting()
                || player.shouldSlowDown() && !player.isSubmergedInWater()
                || player.isGliding() && !player.isSubmergedInWater()
                || player.isSwimming() && !player.input.hasForwardMovement()
                        && !player.isOnGround() && !player.input.playerInput.sneak()
                || player.horizontalCollision && !player.collidedSoftly
                || !invoker.vantuz$canSprint(player.getAbilities().flying)) {
            return;
        }
        player.setSprinting(true);
    }
}
