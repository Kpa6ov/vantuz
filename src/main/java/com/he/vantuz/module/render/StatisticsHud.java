package com.he.vantuz.module.render;

import com.he.vantuz.gui.HudAnchor;
import com.he.vantuz.gui.Theme;
import com.he.vantuz.gui.UiFont;
import com.he.vantuz.gui.statistics.CenterData;
import com.he.vantuz.gui.statistics.StatisticsCenterEntry;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.KeybindSetting;
import com.he.vantuz.setting.ModeSetting;
import com.he.vantuz.statistics.Statistics;
import net.minecraft.client.gui.DrawContext;

import static com.he.vantuz.module.render.StatisticsHudLayout.*;

/** Passive view of the same lifetime counters as the Center. Not the inventory readout HudStats. */
public final class StatisticsHud extends HudWidget {
    private static final String STYLE = "Вид статистики", SERVER = "Текущий сервер";
    private static final String GRID_NAME = "4 × 2", ROW_NAME = "В один ряд", ICON_NAME = "Иконки";
    /** Display native Russian choices (including the editor's get()), but retain the existing wire values. */
    public final ModeSetting layout = add(new ModeSetting(STYLE, GRID_NAME, GRID_NAME, ROW_NAME, ICON_NAME) {
        private String visible(String id) {
            return switch (id == null ? "" : id) {
                case "Classic" -> GRID_NAME;
                case "Horizontal" -> ROW_NAME;
                case "Minimal" -> ICON_NAME;
                default -> id;
            };
        }
        @Override public void set(String id) { super.set(visible(id)); }
        @Override public boolean is(String id) { return super.is(visible(id)); }
        @Override public void fromJson(com.google.gson.JsonElement json) {
            if (json != null && json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) set(json.getAsString());
        }
        @Override public com.google.gson.JsonElement toJson() {
            return new com.google.gson.JsonPrimitive(switch (index()) {
                case ROW -> "Horizontal";
                case ICONS -> "Minimal";
                default -> "Classic";
            });
        }
    });
    public final BoolSetting currentOnly = add(new BoolSetting(SERVER, false));
    public final BoolSetting[] rows = new BoolSetting[FIELDS.length];
    public final KeybindSetting centerKey = add(StatisticsCenterEntry.binding());

    public StatisticsHud() {
        super("Statistics HUD", "Общая статистика локальных аккаунтов по всем серверам или текущему.", 22, 22);
        if (settings.get("HUD Anchor") instanceof ModeSetting anchor) anchor.set(HudAnchor.TOP_LEFT.label());
        appearance.opacity.set(92d);
        for (int i = 0; i < rows.length; i++) {
            boolean first = i == 0;
            rows[i] = add(new BoolSetting(FIELDS[i].label, i < 5) {
                // Use a derived fallback, never mutate during JSON loading: a selected field
                // can still arrive later in that same profile or Undo snapshot.
                @Override public Boolean get() {
                    if (super.get() || !first) return super.get();
                    for (int j = 1; j < rows.length; j++) if (rows[j] != null && rows[j].get()) return false;
                    return true;
                }
                @Override public com.google.gson.JsonElement toJson() { return new com.google.gson.JsonPrimitive(get()); }
                @Override public String displayValue() { return get() ? "on" : "off"; }
                @Override public void toggle() { set(!get()); }
                @Override public void set(Boolean enabled) {
                    // The last visible row cannot be switched off. fromJson still restores the
                    // entire saved mask, without depending on the order settings are applied.
                    if (enabled || !get() || Integer.bitCount(mask()) > 1) super.set(enabled);
                }
            });
        }
    }

    /** Short labels for the narrow HUD editor; the widget itself uses the full reference strings. */
    public static String label(int index) {
        return switch (FIELDS[index]) {
            case NO_MISS -> "Отм. No Miss";
            case FULL_CHARGE -> "Отм. FullCharge";
            default -> FIELDS[index].label;
        };
    }

    public static String hint(String name) {
        if (STYLE.equals(name)) return "Сетка 4 × 2, показатели в один ряд или компактная сетка иконок. Узкое окно меняет только раскладку, не выбор полей.";
        if (SERVER.equals(name)) return "Только текущий сервер. Если выключено, учитываются все серверы всех локальных аккаунтов.";
        for (Field field : FIELDS) if (field.label.equals(name)) return field.hint;
        return null;
    }

    int mask() {
        int mask = 0;
        for (int i = 0; i < rows.length; i++) if (rows[i].get()) mask |= 1 << i;
        return mask;
    }

    private record Key(CenterData.Counts counts, long streak, long minutes, boolean available,
                       int mode, int mask, int width, int height, int gui, float scale, int accounts, boolean incomplete, boolean currentOnly) {}
    private Key measured;
    private Plan plan;

    /** HudRenderer asks for width/height before applying the outer editor matrix. Never use last frame's size. */
    private Plan plan() {
        var window = mc.getWindow();
        var scope = Statistics.allSnapshot();
        var summary = Statistics.allSummary(currentOnly.get());
        var key = new Key(summary.counts(), summary.streak(),
                summary.playMillis() < 0 ? -1 : summary.playMillis() / 60_000, summary.available(),
                layout.index(), mask(), window.getScaledWidth(), window.getScaledHeight(),
                window.getScaleFactor(), renderScale(), scope.accountCount(), scope.incomplete(), currentOnly.get());
        if (!key.equals(measured)) {
            float previous = UiFont.scale();
            try {
                UiFont.setScale(1);
                plan = measure(summary, key.mode, key.mask, key.width, key.height, key.gui, key.scale, key.accounts, key.incomplete, key.currentOnly);
                measured = key;
            } finally {
                UiFont.setScale(previous);
            }
        }
        return plan;
    }

    @Override public int widgetWidth() { return plan().widgetWidth(); }
    @Override public int widgetHeight() { return plan().widgetHeight(); }

    @Override public void renderWidget(DrawContext context, boolean preview) {
        if (!preview && (!isEnabled() || mc.options.hudHidden)) return;
        // A disabled editor preview reads the real snapshot (or dashes), never starts a tracker.
        Plan view = plan();
        int left = appearance.screenX(measured.width, Math.round(view.widgetWidth() * measured.scale), offsetX());
        int top = appearance.screenY(measured.height, Math.round(view.widgetHeight() * measured.scale), offsetY());
        float previous = UiFont.scale();
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        try {
            UiFont.setScale(1);
            matrices.translate(left, top);
            appearance.draw(context, 0, 0, view.widgetWidth(), view.widgetHeight());
            // Use the rounded widget bounds used by HudBox: no separate hit/preview geometry.
            matrices.scale(view.widgetWidth() / (float)view.width(), view.widgetHeight() / (float)view.height());
            paint(context, view);
        } finally {
            matrices.popMatrix();
            UiFont.setScale(previous);
        }
    }

    private void paint(DrawContext c, Plan view) {
        var tr = mc.textRenderer;
        Theme.circle(c, view.padding()+3.5f, view.headY()+8, 3.5f, Theme.ACCENT);
        HEAD.drawBaseline(c,tr,TITLE,view.padding()+14,HEAD.baselineInBox(view.headY(),16),Theme.TEXT);
        LABEL.drawBaseline(c,tr,view.scope(),view.scopeX(),LABEL.baselineInBox(view.headY(),16),Theme.TEXT_DIM);
        for (Cell cell : view.cells()) {
            if (cell.column() != 0)
                c.fill(cell.x(),cell.y(),cell.x()+1,cell.y()+cell.h(),Theme.alpha(Theme.TEXT,35));
            if (view.mode() != ROW) cell.field().icon.draw(c,cell.iconX(),cell.iconY(),Theme.ACCENT);
            if (!cell.label().isEmpty())
                LABEL.drawBaseline(c,tr,cell.label(),cell.labelX(),cell.labelY(),Theme.mix(Theme.TEXT,Theme.TEXT_DIM,.35f));
        }
        UiFont.setScale(valueScale(view.mode()));
        for (Cell cell : view.cells()) VALUE.drawBaseline(c,tr,cell.value(),cell.valueX(),cell.valueY(),Theme.TEXT);
    }
}
