package com.he.vantuz.mixin;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.combat.AutoClicker;
import com.he.vantuz.module.combat.FullCharge;
import com.he.vantuz.module.combat.KillAura;
import com.he.vantuz.module.combat.MaceKiller;
import com.he.vantuz.module.combat.ManualAttackGate;
import com.he.vantuz.module.combat.NoMiss;
import com.he.vantuz.module.combat.PerfectDelay;
import com.he.vantuz.module.combat.SpearSwap;
import com.he.vantuz.multi.MultiSessionManager;
import com.he.vantuz.util.StallLogger;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
    @Shadow
    public ClientWorld world;

    @Inject(method = "tick", at = @At("HEAD"))
    private void vantuz$tickStart(CallbackInfo info) {
        StallLogger.tickStart();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void vantuz$tickEnd(CallbackInfo info) {
        StallLogger.tickEnd();
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void vantuz$renderStart(boolean tick, CallbackInfo info) {
        StallLogger.renderStart();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void vantuz$renderEnd(boolean tick, CallbackInfo info) {
        StallLogger.renderEnd();
    }

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void vantuz$doAttack(CallbackInfoReturnable<Boolean> info) {
        if (VantuzClient.MODULES == null) {
            return;
        }
        KillAura killAura = VantuzClient.MODULES.get(KillAura.class);
        if (killAura != null && killAura.isEnabled() && killAura.ownsClick()) {
            // Only take the click when the aura really hits something. An accepted
            // click with no target used to vanish: no attack packet, no swing.
            if (killAura.onClick()) {
                info.setReturnValue(false);
                return;
            }
        }
        AutoClicker autoClicker = VantuzClient.MODULES.get(AutoClicker.class);
        if (autoClicker != null && autoClicker.isEnabled() && autoClicker.ownsClick()) {
            info.setReturnValue(false);
            return;
        }

        MinecraftClient client = (MinecraftClient) (Object) this;
        if (client.player == null || client.world == null || client.currentScreen != null
                || client.player.isSpectator() || client.player.isRiding() || client.attackCooldown > 0) {
            return;
        }
        NoMiss noMiss = VantuzClient.MODULES.get(NoMiss.class);
        FullCharge fullCharge = VantuzClient.MODULES.get(FullCharge.class);
        boolean noMissVeto = noMiss != null && noMiss.shouldBlock(client);
        boolean chargeVeto = fullCharge != null && fullCharge.shouldBlock(client);
        com.he.vantuz.statistics.Statistics.manual(client,noMissVeto,chargeVeto);
        var decision = ManualAttackGate.decide(noMissVeto, noMissVeto && noMiss.wantsSwing(),
                chargeVeto, chargeVeto && fullCharge.wantsSwing());
        if (decision == ManualAttackGate.Result.PASS) return;
        if (decision == ManualAttackGate.Result.BLOCK_WITH_SWING) {
            // The one-argument ClientPlayerEntity method sends a packet.
            client.player.swingHand(Hand.MAIN_HAND, false);
        }
        info.setReturnValue(false);
    }

    @WrapOperation(method = "handleBlockBreaking", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;updateBlockBreakingProgress(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/math/Direction;)Z"))
    private boolean vantuz$allowHeldMining(ClientPlayerInteractionManager manager, BlockPos pos,
                                                Direction side, Operation<Boolean> original) {
        NoMiss noMiss = VantuzClient.MODULES == null ? null : VantuzClient.MODULES.get(NoMiss.class);
        if (noMiss != null && noMiss.blocksBlockBreaking((MinecraftClient) (Object) this)) {
            if (manager.isBreakingBlock()) manager.cancelBlockBreaking();
            return false;
        }
        return original.call(manager, pos, side);
    }

    // While SpearSwap owns a held attack the trigger item is only a hand marker, like a spear
    // in vanilla: holding LMB must not start mining the aimed block between spear stabs.
    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void vantuz$spearSwapHoldBreaking(boolean breaking, CallbackInfo info) {
        MinecraftClient client = (MinecraftClient) (Object) this;
        if (!SpearSwap.ownsHold(client)) return;
        if (breaking && client.interactionManager != null && client.interactionManager.isBreakingBlock()) {
            client.interactionManager.cancelBlockBreaking();
        }
        info.cancel();
    }

    @Inject(method = "handleInputEvents", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z", ordinal = 0))
    private void vantuz$perfectDelayBeforeUse(CallbackInfo info) {
        if (!MultiSessionManager.isBackground()) {
            PerfectDelay.beforeUseInputs();
        }
    }

    @WrapOperation(method = "handleInputEvents", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MinecraftClient;doItemUse()V", ordinal = 0))
    private void vantuz$perfectDelayFreshPress(MinecraftClient client, Operation<Void> original) {
        if (MultiSessionManager.isBackground()) {
            original.call(client);
            return;
        }
        PerfectDelay.freshPress();
        original.call(client);
        PerfectDelay.afterFreshUse();
    }

    @WrapOperation(method = "handleInputEvents", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MinecraftClient;doItemUse()V", ordinal = 1))
    private void vantuz$perfectDelayHeldRepeat(MinecraftClient client, Operation<Void> original) {
        if (MultiSessionManager.isBackground()) {
            original.call(client);
            return;
        }
        PerfectDelay.beginHeldRepeat();
        try {
            original.call(client);
        } finally {
            PerfectDelay.endHeldRepeat();
        }
        // Vanilla may have started the next charge on this held repeat; adopt it for the next shot.
        PerfectDelay.afterHeldUse();
    }

    @WrapOperation(method = "doItemUse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;interactItem(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/util/Hand;)Lnet/minecraft/util/ActionResult;"))
    private ActionResult vantuz$perfectDelayHeldCrossbow(ClientPlayerInteractionManager manager,
            PlayerEntity player, Hand hand, Operation<ActionResult> original) {
        ActionResult veto = PerfectDelay.heldCrossbowResult(player, hand);
        return veto != null ? veto : original.call(manager, player, hand);
    }

    // A held-repeat veto consumes the use loop but did not use the item.
    @WrapWithCondition(method = "doItemUse", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/render/item/HeldItemRenderer;resetEquipProgress(Lnet/minecraft/util/Hand;)V"))
    private boolean vantuz$perfectDelayEquipProgress(HeldItemRenderer renderer, Hand hand) {
        return !PerfectDelay.vetoEquipReset(hand);
    }

    @Inject(method = "onWindowFocusChanged", at = @At("HEAD"))
    private void vantuz$perfectDelayFocus(boolean focused, CallbackInfo info) {
        if (!focused && !MultiSessionManager.isBackground()) {
            PerfectDelay.cancelCycle();
        }
    }

    /** A background join must not replace the renderer's, particles' or camera's world. */
    @Inject(method = "joinWorld", at = @At("HEAD"), cancellable = true)
    private void vantuz$joinWorld(ClientWorld newWorld, CallbackInfo info) {
        if (MultiSessionManager.isBackground()) {
            this.world = newWorld;
            info.cancel();
        } else if (this.world != newWorld) {
            KillAura.worldChanged();
            MaceKiller.worldChanged();
            PerfectDelay.cancelCycle();
            com.he.vantuz.statistics.Statistics.worldChanging();
        }
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screen/Screen;ZZ)V", at = @At("HEAD"))
    private void vantuz$clearCombatOnDisconnect(Screen screen, boolean transferring, boolean stopSounds, CallbackInfo info) {
        if (!MultiSessionManager.isBackground()) {
            KillAura.worldChanged();
            MaceKiller.worldChanged();
            PerfectDelay.cancelCycle();
        }
    }

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void vantuz$setScreen(Screen screen, CallbackInfo info) {
        if (MultiSessionManager.isBackground()) {
            info.cancel();
        } else if (screen != null) {
            KillAura.screenOpening(screen);
            PerfectDelay.cancelCycle();
        }
    }

    @Inject(method = "setScreenAndRender", at = @At("HEAD"), cancellable = true)
    private void vantuz$setScreenAndRender(Screen screen, CallbackInfo info) {
        if (MultiSessionManager.isBackground()) {
            info.cancel();
        }
    }

    @Inject(method = "setCameraEntity", at = @At("HEAD"), cancellable = true)
    private void vantuz$setCameraEntity(Entity entity, CallbackInfo info) {
        if (MultiSessionManager.isBackground()) {
            info.cancel();
        }
    }
}
