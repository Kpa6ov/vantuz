package com.he.vantuz.mixin;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.render.MediaPlayer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets the media player's transport buttons work while a container (the inventory,
 * a chest, ...) is open. The HUD is drawn behind such a screen, so the click has to be
 * claimed before vanilla turns it into a slot click.
 *
 * <p>The check runs at the HEAD of {@link HandledScreen#mouseClicked(Click, boolean)}: it
 * returns true only when the point is inside the media panel, in which case the click is
 * consumed and vanilla never sees it. A click outside the panel does not cancel
 * anything, so normal slot interaction is untouched.
 *
 * <p>Drawing is not hooked here: the panel is painted above the container screen and its
 * darkening by {@code ScreenEvents.AFTER_RENDER}, which {@link MediaPlayer} registers
 * itself (see {@link MediaPlayer#renderOverScreen(net.minecraft.client.gui.DrawContext)}).
 * That pass runs after the complete screen render, so the panel is not covered by the
 * screen's own parts (creative tabs, tooltips) and keeps the brightness it has in the
 * world, while the HUD pass skips the widget for as long as a container screen is open.
 */
@Mixin(HandledScreen.class)
public class HandledScreenMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void vantuz$mediaPlayerClick(Click click, boolean doubled,
                                              CallbackInfoReturnable<Boolean> info) {
        if (VantuzClient.MODULES == null) {
            return;
        }
        MediaPlayer media = VantuzClient.MODULES.get(MediaPlayer.class);
        if (media != null && media.handleClick(click.x(), click.y(), click.button())) {
            info.setReturnValue(true);
        }
    }
}
