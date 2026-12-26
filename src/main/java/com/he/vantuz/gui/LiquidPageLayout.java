package com.he.vantuz.gui;

/** The layout of full-width Liquid pages. Convert shared edges, not independent widths. */
final class LiquidPageLayout {
    record Box(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean contains(double mx, double my) {
            return mx >= x && mx < right() && my >= y && my < bottom();
        }
        Box clip(int top, int bottom) {
            int yy = Math.max(y, top);
            return new Box(x, yy, w, Math.max(0, Math.min(bottom(), bottom) - yy));
        }
    }

    private final int x, y;
    private final float scale;
    static final int COLUMNS = 3, CARD_X = 30, CARD_Y = 144, CARD_W = 296, GAP = 16;
    static final int ACCOUNT_H = 200, STYLE_H = 187;

    LiquidPageLayout(int x, int y, float scale) { this.x = x; this.y = y; this.scale = scale; }
    int dx(double n) { return (int)Math.round(n * scale); }
    Box box(double left,double top,double width,double height) {
        int l = x + dx(left), t = y + dx(top);
        return new Box(l,t,x + dx(left + width) - l,y + dx(top + height) - t);
    }
    static int gridLeft(int index) { return CARD_X + (index % COLUMNS) * (CARD_W + GAP); }
    static int gridTop(int index,int h) { return CARD_Y + (index / COLUMNS) * (h + GAP); }
    Box homeButton(int i) {
        return switch(i) {
            case 0 -> box(347,273,286,38);
            case 1 -> box(347,327,286,30);
            case 2 -> box(347,373,286,30);
            case 3 -> box(347,419,286,30);
            default -> throw new IndexOutOfBoundsException(i);
        };
    }
}