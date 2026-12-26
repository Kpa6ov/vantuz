package com.he.vantuz.gui;

import com.he.vantuz.gui.crosshair.CrosshairSettings;
import java.util.Locale;
import java.util.Map;

/** Four shortcuts into the native editor schema, not a second set of preferences. */
final class LiquidCrosshairControls {
    static final int[] FORMS = {1, 3, 2, 7};
    static final String[] LABELS = {"Крест", "Круг", "Точка", "Уголки"};
    enum Range {
        SIZE("Размер", "size", 1, 40, 1),
        WIDTH("Толщина", "width", .5, 8, .5),
        GAP("Зазор", "gap", 0, 20, 1);
        final String label, field;
        final double min, max, step;
        Range(String label, String field, double min, double max, double step) {
            this.label=label; this.field=field; this.min=min; this.max=max; this.step=step;
        }
        double sample(double ratio) {
            return min + Math.round(Math.clamp(Double.isFinite(ratio) ? ratio : 0, 0, 1)*(max-min)/step)*step;
        }
    }

    static CrosshairSettings reset(CrosshairSettings s) {
        // Only roll back the quick controls: do not touch presets, PNG contents, effects or keybind.
        var d=CrosshairSettings.defaults();
        return s.withAll(Map.of("shape",s.integer("shape")==8?8:d.integer("shape"),
                "size",d.number("size"),"width",d.number("width"),"gap",d.number("gap"),
                "outline",d.flag("outline"),"dot",d.flag("dot"),"color",d.text("color"),"mode",d.integer("mode")));
    }
    static String kd(long kills,long deaths) {
        return kills<0 || deaths<=0 ? "—" : String.format(Locale.ROOT,"%.2f",kills/(double)deaths).replace('.',',');
    }
    static String value(double n) { return n==(int)n?Integer.toString((int)n):Double.toString(n).replace('.',','); }
    private LiquidCrosshairControls() {}
}
