package com.he.vantuz.mixin;

import com.he.vantuz.module.combat.Hitboxes;
import net.minecraft.component.type.AttackRangeComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla's AttackRangeComponent.isWithinRange adds hitboxMargin to the weapon's
 * effective max range. Expanding it therefore widens the client-side attack range
 * check for items carrying the ATTACK_RANGE component.
 */
@Mixin(AttackRangeComponent.class)
public class AttackRangeComponentMixin {
    @Inject(method = "hitboxMargin", at = @At("RETURN"), cancellable = true)
    private void vantuz$attackMargin(CallbackInfoReturnable<Float> info) {
        Hitboxes hitboxes = Hitboxes.INSTANCE;
        if (hitboxes == null) {
            return;
        }
        float extra = hitboxes.attackMargin();
        if (extra > 0.0f) {
            info.setReturnValue(info.getReturnValueF() + extra);
        }
    }
}
