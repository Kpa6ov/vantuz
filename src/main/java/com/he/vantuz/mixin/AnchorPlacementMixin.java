package com.he.vantuz.mixin;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.combat.CrystalAura;
import com.he.vantuz.multi.MultiSessionManager;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MinecraftClient.class)
public abstract class AnchorPlacementMixin {
    @WrapOperation(method = "doItemUse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;interactBlock(Lnet/minecraft/client/network/ClientPlayerEntity;Lnet/minecraft/util/Hand;Lnet/minecraft/util/hit/BlockHitResult;)Lnet/minecraft/util/ActionResult;"))
    private ActionResult vantuz$placeAnchor(ClientPlayerInteractionManager manager, ClientPlayerEntity player,
            Hand hand, BlockHitResult hit, Operation<ActionResult> original) {
        var stack = player.getStackInHand(hand);
        boolean crystal = stack.isOf(Items.END_CRYSTAL);
        if ((!crystal && !stack.isOf(Items.RESPAWN_ANCHOR)) || VantuzClient.MODULES == null || MultiSessionManager.isBackground())
            return original.call(manager, player, hand, hit);
        var aura = VantuzClient.MODULES.get(CrystalAura.class);
        if (aura == null || !aura.isEnabled()) return original.call(manager, player, hand, hit);
        if (crystal) {
            var base = hit.getBlockPos().toImmutable();
            boolean eligible = aura.canTrackCrystal(player, base);
            var result = original.call(manager, player, hand, hit);
            if (eligible && result.isAccepted()) aura.crystalPlaced(player, base.up());
            return result;
        }
        var pos = new ItemPlacementContext(player, hand, stack, hit).getBlockPos().toImmutable();
        var world = player.getEntityWorld();
        boolean existing = world.getBlockState(pos).isOf(Blocks.RESPAWN_ANCHOR);
        var result = original.call(manager, player, hand, hit);
        if (result.isAccepted() && !existing && world.getBlockState(pos).isOf(Blocks.RESPAWN_ANCHOR))
            aura.anchorPlaced(player, pos);
        return result;
    }
}
