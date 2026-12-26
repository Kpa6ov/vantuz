package com.he.vantuz.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** A Vantuz detail screen paints one optical sheet, not a second vanilla blur or menu texture.
 * The native renderBackground still supplies the title panorama and deferred subtitles. */
public abstract class VantuzGlassScreen extends Screen {
    protected VantuzGlassScreen(Text title) { super(title); }

    @Override protected void applyBlur(DrawContext context) { }
    @Override protected void renderDarkening(DrawContext context) { }

    protected final void glassWindow(DrawContext ctx, int x, int y, int w, int h,
                                     int mouseX, int mouseY, float scale) {
        int radius = Math.max(1, Math.round(LiquidAppearance.snapshot().radius() * scale));
        LiquidSurface.drawWindow(ctx, x, y, w, h, radius, mouseX, mouseY, scale, Theme.opacity);
    }
}
