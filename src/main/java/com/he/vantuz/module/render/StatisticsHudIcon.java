package com.he.vantuz.module.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * StatisticsHUD.html paths in a single resource-managed mask shared by both widgets.
 * Columns follow this enum, rows are 1x..4x. Header is the 17px variant of chart.
 * Tint only at draw time; switching accent, monitor or GUI scale allocates no textures.
 */
public enum StatisticsHudIcon {
    CHART, SWORD, SKULL, TARGET, CUP, BOLT, CLOCK, TOTEM, RANGE, HEART, HEADER;

    private static final Identifier SHEET = Identifier.of("vantuz", "textures/gui/statistics_hud.png");
    private static final int CELL = 72, INSET = 2, WIDTH = CELL * values().length, HEIGHT = CELL * 4;

    public void draw(DrawContext context, int x, int y, int size, int color) {
        int base = this == HEADER ? 17 : 15;
        float screen = MinecraftClient.getInstance().getWindow().getScaleFactor();
        float matrix = Math.abs(context.getMatrices().m00());
        int density = Math.clamp(Math.round(screen * matrix * size / base), 1, 4);
        int pixels = base * density;
        context.drawTexture(RenderPipelines.GUI_TEXTURED, SHEET, x, y,
                CELL * ordinal() + INSET, CELL * (density - 1) + INSET,
                size, size, pixels, pixels, WIDTH, HEIGHT, color);
    }

    /** Thirteen monochrome, tintable symbols. This sheet does not alter FightTracker's original UVs. */
    enum Compact {
        SWORD, SKULL, TREND, CUP, BOLT, PERCENT, TOTEM, TARGET, CROWN, CLOCK, RANGE, MISS, CHARGE;

        private static final Identifier SHEET = Identifier.of("vantuz", "textures/gui/statistics_compact.png");
        private static final int COLS = values().length, SIZE = 17;

        void draw(DrawContext context, int x, int y, int color) {
            float scale = MinecraftClient.getInstance().getWindow().getScaleFactor() * Math.abs(context.getMatrices().m00());
            int pixels = SIZE * Math.clamp(Math.round(scale), 1, 4);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, SHEET, x, y, CELL*ordinal()+INSET,
                    CELL*(pixels/SIZE-1)+INSET, SIZE,SIZE,pixels,pixels,COLS*CELL,4*CELL,color);
        }
    }
}
