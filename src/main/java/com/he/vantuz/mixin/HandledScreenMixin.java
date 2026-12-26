package com.he.vantuz.mixin;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.extras.InventoryHelper;
import com.he.vantuz.module.render.MediaPlayer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The legacy media mixin remains unregistered; MediaContainerInput already handles its input. */
@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void vantuz$mediaPlayerClick(Click click, boolean doubled, CallbackInfoReturnable<Boolean> info) {
        if (VantuzClient.MODULES == null) return;
        InventoryHelper helper = InventoryHelper.instance();
        if (helper != null) helper.end();
        MediaPlayer media = VantuzClient.MODULES.get(MediaPlayer.class);
        if (media != null && media.handleClick(click.x(), click.y(), click.button())) info.setReturnValue(true);
    }

    /** Observe the slot branch, after recipe book, screen children and media get first refusal. */
    @Mixin(HandledScreen.class)
    public static abstract class InventoryInput {
        @Shadow protected int x;
        @Shadow protected int y;
        @Shadow private boolean doubleClicking;
        @Shadow private Slot getSlotAt(double px, double py) { throw new AssertionError(); }
        @Shadow protected abstract void onMouseClick(Slot slot, int id, int button, SlotActionType type);

        @WrapOperation(method = "mouseClicked(Lnet/minecraft/client/gui/Click;Z)Z", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;onMouseClick(Lnet/minecraft/screen/slot/Slot;IILnet/minecraft/screen/slot/SlotActionType;)V"))
        private void vantuz$press(HandledScreen<?> screen, Slot slot, int id, int button, SlotActionType type,
                                   Operation<Void> original, Click click, boolean doubled) {
            InventoryHelper helper = InventoryHelper.instance();
            InventoryHelper.Prepared before = helper == null || !helper.isEnabled() ? null
                    : helper.prepare(screen, slot, id, button, type, doubleClicking, x, y);
            original.call(screen, slot, id, button, type);
            if (before != null) helper.begin(before, click.x(), click.y(), x, y);
        }

        @Inject(method = "mouseDragged(Lnet/minecraft/client/gui/Click;DD)Z", at = @At("HEAD"), cancellable = true)
        private void vantuz$drag(Click click, double dx, double dy, CallbackInfoReturnable<Boolean> info) {
            InventoryHelper helper = InventoryHelper.instance();
            if (helper != null && helper.drag((HandledScreen<?>)(Object)this, click.button(), x, y,
                    click.x(), click.y(), this::getSlotAt,
                    slot -> onMouseClick(slot, slot.id, click.button(), SlotActionType.QUICK_MOVE)))
                info.setReturnValue(true);
        }

        @Inject(method = "mouseReleased(Lnet/minecraft/client/gui/Click;)Z", at = @At("HEAD"))
        private void vantuz$release(Click click, CallbackInfoReturnable<Boolean> info) {
            InventoryHelper helper = InventoryHelper.instance();
            if (helper != null) helper.end();
        }

        @Inject(method = {"init()V", "removed()V"}, at = @At("HEAD"))
        private void vantuz$layoutOrClose(CallbackInfo info) {
            InventoryHelper helper = InventoryHelper.instance();
            if (helper != null) helper.end();
        }
    }

    /** Native focus may be lost and regained between two client ticks. */
    @Mixin(MinecraftClient.class)
    public static abstract class WindowFocus {
        @Inject(method = "onWindowFocusChanged(Z)V", at = @At("HEAD"))
        private void vantuz$endOnBlur(boolean focused, CallbackInfo info) {
            if (!focused) {
                InventoryHelper helper = InventoryHelper.instance();
                if (helper != null) helper.end();
            }
        }
    }
}
