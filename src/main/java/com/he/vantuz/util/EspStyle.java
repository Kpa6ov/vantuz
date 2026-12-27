package com.he.vantuz.util;

import net.minecraft.client.render.DrawStyle;

/**
 * Shared fill/outline/range rules for the ESP modules. Kept free of client state
 * so EspComfortCheck can exercise them in an isolated JVM.
 *
 * <p>Style convention (same as the Hitboxes ESP): the stroke uses the colour
 * setting as configured, the fill uses the Fill % alpha over the colour's RGB.
 */
public final class EspStyle {
    /** Practical search window for the "Range 0 = unlimited" mode (loaded chunks beyond this are rare). */
    public static final double UNLIMITED_RANGE = 256.0;

    private EspStyle() {
    }

    /** 0..100 % to a 0..255 alpha byte; out-of-range values are clamped. */
    public static int fillAlpha(double fillPercent) {
        double clamped = Math.max(0.0, Math.min(100.0, fillPercent));
        return (int) Math.round(clamped / 100.0 * 255.0);
    }

    /** Fill colour: alpha from Fill %, RGB from the colour setting. */
    public static int fillColor(int baseColor, double fillPercent) {
        return (fillAlpha(fillPercent) << 24) | (baseColor & 0x00FFFFFF);
    }

    /**
     * Stroke is the base colour as configured; fill gets the Fill % alpha and the
     * base RGB. Returns null when outline is off and Fill is 0 (nothing to draw).
     */
    public static DrawStyle style(int baseColor, double lineWidth, double fillPercent, boolean outline) {
        boolean hasFill = fillPercent > 0.0;
        if (!outline && !hasFill) {
            return null;
        }
        if (outline && hasFill) {
            return DrawStyle.filledAndStroked(baseColor, (float) lineWidth, fillColor(baseColor, fillPercent));
        }
        if (outline) {
            return DrawStyle.stroked(baseColor, (float) lineWidth);
        }
        return DrawStyle.filled(fillColor(baseColor, fillPercent));
    }

    /** Range 0 (or less) means no distance limit. */
    public static boolean withinRange(double distanceSquared, double range) {
        return range <= 0.0 || distanceSquared <= range * range;
    }

    /** Block-entity scans need an integer radius; Range 0 uses UNLIMITED_RANGE. */
    public static double effectiveRange(double range) {
        return range <= 0.0 ? UNLIMITED_RANGE : range;
    }
}
