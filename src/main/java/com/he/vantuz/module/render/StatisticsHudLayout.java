package com.he.vantuz.module.render;

import com.he.vantuz.gui.UiFont;
import com.he.vantuz.statistics.Statistics.Summary;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import static com.he.vantuz.module.render.StatisticsHudIcon.Compact.*;

/** Intrinsic CSS geometry, not an extra HUD scale. Width is measured before anchor placement. */
final class StatisticsHudLayout {
    enum Field {
        KILLS("Убийства", SWORD, "Подтверждённые убийства, независимо от исхода боя."),
        DEATHS("Смерти", SKULL, "Смерти игрока, не число поражений."),
        KD("K/D", TREND, "Убийства / смерти. Без смертей показывается прочерк."),
        WINS("Победы", CUP, "Бои с подтверждённой победой."),
        STREAK("Серия побед", BOLT, "Текущая серия побед только активного аккаунта."),
        WIN_RATE("Процент побед", PERCENT, "Доля побед среди боёв с известным исходом."),
        BEST("Лучшая серия", CROWN, "Наибольшая серия побед."),
        TIME("В игре", CLOCK, "Суммарное время в игре, а не только в бою."),
        TOTEMS("Тотемы", TOTEM, "Срабатывания ваших тотемов."),
        ACCURACY("Точность", TARGET, "Ручные попадания / (попадания + промахи). Без отмен."),
        DISTANCE("Ср. дальность", RANGE, "Средняя оценка расстояния до хитбокса по измеренным ударам."),
        NO_MISS("Отменено No Miss", MISS, "Ручные атаки, отклонённые No Miss, включая совместные отмены."),
        FULL_CHARGE("Отменено FullCharge", CHARGE, "Ручные атаки, отклонённые FullCharge, включая совместные отмены.");

        final String label, hint;
        final StatisticsHudIcon.Compact icon;

        Field(String label, StatisticsHudIcon.Compact icon, String hint) {
            this.label = label;
            this.icon = icon;
            this.hint = hint;
        }

        // Preserve the serialized BoolSetting label; distinguish the active-account metric on screen.
        String displayLabel(boolean tight) {
            return switch (this) {
                case STREAK -> "Серия";
                case WIN_RATE -> tight ? "% побед" : "Победы, %";
                case BEST -> tight ? "Рекорд" : "Лучшая серия";
                case DISTANCE -> tight ? "Дальность" : label;
                case NO_MISS -> tight ? "No Miss" : "Отм. No Miss";
                case FULL_CHARGE -> tight ? "FullCharge" : "Отм. FullCharge";
                default -> label;
            };
        }

        String value(Summary summary) {
            if (!summary.available()) return DASH;
            var c = summary.counts();
            return switch (this) {
                case KILLS -> integer(c.kills());
                case DEATHS -> integer(c.deaths());
                case KD -> c.kills() < 0 || c.deaths() <= 0 ? DASH
                        : decimal(BigDecimal.valueOf(c.kills()), BigDecimal.valueOf(c.deaths()), 2);
                case WINS -> integer(c.wins());
                case STREAK -> integer(summary.streak());
                case WIN_RATE -> percent(c.wins(), c.losses(), 2);
                case BEST -> integer(c.bestStreak());
                case TIME -> summary.playMillis() < 0 ? DASH
                        : integer(summary.playMillis() / 3_600_000) + " ч " + (summary.playMillis() / 60_000 % 60) + " мин";
                case TOTEMS -> integer(c.totems());
                case ACCURACY -> percent(c.manualHits(), c.manualMisses(), 1);
                case DISTANCE -> c.rangeCount() <= 0 || !Double.isFinite(c.rangeSum()) || c.rangeSum() < 0 ? DASH
                        : "≈ " + decimal(BigDecimal.valueOf(c.rangeSum()), BigDecimal.valueOf(c.rangeCount()), 2) + " м";
                case NO_MISS -> integer(c.noMiss());
                case FULL_CHARGE -> integer(c.fullCharge());
            };
        }
    }

    private static final String DASH = "—";
    static final Field[] FIELDS = Field.values();
    static final int GRID = 0, ROW = 1, ICONS = 2;
    static final int ICON = 17;
    static final String TITLE = "Статистика";
    static final UiFont HEAD = UiFont.CENTER_13, LABEL = UiFont.CENTER_12, VALUE = UiFont.TITLE;
    // Keep ordinals and old BoolSetting keys intact. This is presentation order only.
    private static final Field[] ORDER = {Field.KILLS, Field.DEATHS, Field.KD, Field.WINS,
            Field.STREAK, Field.WIN_RATE, Field.TOTEMS, Field.ACCURACY, Field.BEST, Field.TIME,
            Field.DISTANCE, Field.NO_MISS, Field.FULL_CHARGE};

    private static String integer(long value) {
        if (value < 0) return DASH;
        StringBuilder text = new StringBuilder(Long.toString(value));
        for (int i = text.length() - 3; i > 0; i -= 3) text.insert(i, ' ');
        return text.toString();
    }

    private static String decimal(BigDecimal n, BigDecimal d, int scale) {
        return n.divide(d, scale, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    private static String percent(long yes, long no, int digits) {
        if (yes < 0 || no < 0 || (yes == 0 && no == 0)) return DASH;
        var n = BigDecimal.valueOf(yes);
        return decimal(n.movePointRight(2), n.add(BigDecimal.valueOf(no)), digits) + "%";
    }

    /** Coordinates in the reference's HUD design pixels. Drawing, anchor, editor and hit box share one Plan. */
    record Cell(Field field, String label, String value, int row, int column, int x, int y, int w, int h,
                int iconX, int iconY, int labelX, int labelY, int valueX, int valueY) {}
    record Plan(int width, int height, int widgetWidth, int widgetHeight, int padding, int headY,
                int scopeX, String scope, int mode, List<Cell> cells) {}
    private record Measure(Field field, String value, int valueWidth) {}

    static float valueScale(int mode) { return (mode == ICONS ? 15f : 17f) / 14f; }

    /** At GUI scale 1 keep the reference physically readable. At GUI 2 the reference unit is 1/2 GUI px. */
    static Plan measure(Summary summary, int mode, int mask, int screenWidth, int screenHeight, int gui,
                        float outer, int accounts, boolean incomplete, boolean currentOnly) {
        String scope = (currentOnly ? "Текущий сервер" : "Все аккаунты · " + accounts)
                + (incomplete ? " · неполно" : "");
        mask &= (1 << FIELDS.length) - 1;
        if (mask == 0) mask = 1;
        var items = new ArrayList<Measure>();
        float old = UiFont.scale();
        try {
            UiFont.setScale(valueScale(mode));
            for (Field field : ORDER) if ((mask & 1 << field.ordinal()) != 0) {
                String value = field.value(summary);
                items.add(new Measure(field, value, VALUE.width(null, value)));
            }
            UiFont.setScale(1);
            return arrange(mode, items, screenWidth, screenHeight, gui, outer, scope);
        } finally {
            UiFont.setScale(old);
        }
    }

    private static Plan arrange(int mode, List<Measure> items, int screenW, int screenH,
                                int gui, float outer, String scope) {
        float unit = gui < 2 ? 1f : .5f;
        int availableW = Math.max(1, (int) Math.floor((screenW - 4) / (outer * unit)));
        int availableH = Math.max(1, (int) Math.floor((screenH - 4) / (outer * unit)));
        int n = items.size(), maxCols = mode == ROW ? n : Math.min(4, n);
        int px = mode == GRID ? 15 : 10, top = mode == GRID ? 11 : mode == ROW ? 8 : 10;
        int bottom = mode == GRID ? 13 : 10, firstY = top + 16 + (mode == ROW ? 7 : 10);
        int rowH = mode == ICONS ? 19 : mode == GRID ? 37 : 38;
        int rowGap = mode == GRID ? 12 : 9;
        int headWidth = 14 + HEAD.width(null, TITLE) + 10 + LABEL.width(null, scope);
        int nominal = mode == GRID ? 111 : mode == ROW ? 91 : 82;
        int cellW = Math.max(nominal, minCellWidth(items, mode, false));
        boolean tight = px * 2 + maxCols * cellW > availableW;
        if (tight) {
            px = 6;
            cellW = minCellWidth(items, mode, true);
        }
        int cap = Math.clamp((availableW - 2*px) / cellW, 1, maxCols);
        int rows = (n + cap - 1) / cap;
        // First compact labels and insets, then balance rows (no orphan 7+1).
        // If both axes are exhausted, choose the fewest extra columns needed to improve the fit.
        for (int c = cap+1; c <= maxCols; c++) {
            int trialRows = (n+c-1)/c;
            if (trialRows == rows) continue;
            float current = fit(items.size(), rows, cellW, px, firstY, bottom, rowH, rowGap, headWidth, availableW, availableH);
            if (current >= 1 || fit(n, trialRows, cellW, px, firstY, bottom, rowH, rowGap, headWidth, availableW, availableH) <= current) continue;
            rows = trialRows;
        }
        int cols = (n + rows - 1) / rows;
        int width = 2*px + Math.max(headWidth, cols*cellW);
        int height = firstY + rows*rowH + (rows-1)*rowGap + bottom;
        int content = width - 2*px;
        var cells = new ArrayList<Cell>(n);
        int k = 0;
        for (int row = 0; row < rows; row++) {
            int count = n/rows + (row < n%rows ? 1 : 0);
            for (int col = 0; col < count; col++, k++) {
                Measure m = items.get(k);
                int x = px + col * content / cols, y = firstY + row * (rowH + rowGap);
                int w = px + (col+1)*content / cols - x;
                int inset = col == 0 ? 1 : (tight ? 4 : mode == GRID ? 10 : 7);
                int gap = tight ? 3 : mode == ICONS ? 5 : 6;
                if (mode == ICONS) {
                    // A percent value can use 1–3 px more than the HTML font. Spend its
                    // local gutters first, without widening all four columns or slicing digits.
                    inset = Math.min(inset, Math.max(3, w - ICON - gap - m.valueWidth - 1));
                    gap = Math.min(gap, Math.max(2, w - inset - ICON - m.valueWidth - 1));
                }
                int ix = x + inset, iy = y + (rowH - ICON)/2;
                String label = mode == ICONS ? "" : m.field.displayLabel(tight);
                int lx = mode == ROW ? x + (w - LABEL.width(null,label))/2 : ix + ICON + (tight ? 3 : 6);
                int vx = mode == ROW ? x + (w - m.valueWidth)/2 : ix + ICON + gap;
                int ly = LABEL.baselineInBox(y, 15);
                int valueTop = y + (mode == GRID ? 17 : mode == ROW ? 18 : 0);
                UiFont.setScale(valueScale(mode));
                int vy = VALUE.baselineInBox(valueTop, mode == ICONS ? 19 : 20);
                UiFont.setScale(1);
                cells.add(new Cell(m.field, label, m.value, row,col,x,y,w,rowH,ix,iy,lx,ly,vx,vy));
            }
        }
        float factor = unit * Math.min(1f, Math.min(availableW/(float)width, availableH/(float)height));
        int ww = Math.max(1,Math.round(width*factor)), wh = Math.max(1,Math.round(height*factor));
        return new Plan(width,height,ww,wh,px,top,width-px-LABEL.width(null,scope),scope,mode,List.copyOf(cells));
    }

    private static float fit(int n, int rows, int cellW, int px, int firstY, int bottom, int rowH, int gap,
                             int headWidth, int availableW, int availableH) {
        int cols = (n+rows-1)/rows;
        int w = 2*px + Math.max(headWidth, cols*cellW), h = firstY + rows*rowH + (rows-1)*gap + bottom;
        return Math.min(1f, Math.min(availableW/(float)w, availableH/(float)h));
    }

    private static int minCellWidth(List<Measure> items, int mode, boolean tight) {
        int width = 1;
        for (Measure item : items) {
            int text = mode == ICONS ? item.valueWidth
                    : Math.max(item.valueWidth, LABEL.width(null,item.field.displayLabel(tight)));
            int insets = tight ? 4 : mode == GRID ? 10 : 7;
            int icon = mode == ROW ? 0 : ICON + (tight ? 3 : mode == ICONS ? 5 : 6);
            int min = mode == ICONS ? 3 + ICON + 2 + text + 1 : insets + icon + text + (tight ? 3 : 5);
            width = Math.max(width, min);
        }
        return width;
    }

    private StatisticsHudLayout() {}
}

