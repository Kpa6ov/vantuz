package com.he.vantuz.mixin;

import com.he.vantuz.module.extras.ChatPrefix;
import com.he.vantuz.module.extras.DeathCoords;
import com.he.vantuz.multi.MultiSessionManager;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.packet.s2c.play.DeathMessageS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public class ClientPlayNetworkHandlerMixin {
    /** Background sessions must not open the loading screen or wait on the active renderer. */
    @Inject(method = "startWorldLoading", at = @At("HEAD"), cancellable = true)
    private void vantuz$skipBackgroundLoading(ClientPlayerEntity player, ClientWorld world,
                                                   LevelLoadingScreen.WorldEntryReason reason, CallbackInfo info) {
        if (MultiSessionManager.isBackground()) {
            info.cancel();
        }
    }

    /** ChatPrefix edits only player chat; sendChatCommand is a separate method and stays untouched. */
    @ModifyVariable(method = "sendChatMessage", at = @At("HEAD"), argsOnly = true)
    private String vantuz$chatPrefix(String message) {
        return ChatPrefix.apply(message);
    }

    /** Fires before the death screen is opened or AutoRespawn reacts. */
    @Inject(method = "onDeathMessage", at = @At("HEAD"))
    private void vantuz$deathCoords(DeathMessageS2CPacket packet, CallbackInfo info) {
        DeathCoords.onDeathMessage(packet.playerId());
    }
}
