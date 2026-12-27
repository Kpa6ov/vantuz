package com.he.vantuz.mixin;

import com.he.vantuz.module.render.Fullbright;
import com.he.vantuz.module.world.XRay;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.client.render.LightmapTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LightmapTextureManager.class)
public class LightmapTextureManagerMixin {
    /**
     * Gamma is a [0,1] option, but the lightmap shader handles much larger
     * factors. Override only the value read for brightness, so the stored
     * option stays valid and options.txt does not log save errors.
     */
    @Redirect(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/option/SimpleOption;getValue()Ljava/lang/Object;"))
    private Object vantuz$brightness(SimpleOption<?> option) {
        Fullbright fullbright = Fullbright.INSTANCE;
        XRay xray = XRay.INSTANCE;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options != null && option == client.options.getGamma()) {
            // Existing Fullbright keeps its own gamma and precedence.
            if (fullbright != null && fullbright.isEnabled()) {
                return fullbright.gammaValue();
            }
            // XRay's own Fullbright (default on) only while XRay is active.
            if (xray != null && xray.isFullbrightActive()) {
                return 15.0;
            }
        }
        return option.getValue();
    }
}
