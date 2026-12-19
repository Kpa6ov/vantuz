package com.he.vantuz.gui;

import com.he.vantuz.VantuzClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/** The approved Vantuz glyph. The caller paints the accent tile underneath. */
public final class VantuzLogo {
    public static final Identifier TEXTURE =
            Identifier.of(VantuzClient.MOD_ID, "textures/gui/vantuz_logo.png");
    private static final int SIZE = 256;

    private VantuzLogo() {}

    /** Draws the glyph over an already painted tile; the 256px glyph fills the given square. */
    public static void draw(DrawContext context, int x, int y, int size) {
        context.drawTexture(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0.0f, 0.0f,
                size, size, SIZE, SIZE, SIZE, SIZE);
    }
}
