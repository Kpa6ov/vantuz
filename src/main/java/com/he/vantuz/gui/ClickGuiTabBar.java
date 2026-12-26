package com.he.vantuz.gui;

/** One row of navigation. Only inline pages can be selected or persisted;
 * Statistics and Gallery are links whose parent retains its original page. */
final class ClickGuiTabBar {
    enum Tab { MODULES, ACCOUNTS, CONFIGS, HUD }
    enum Entry {
        MODULES("Модули", Tab.MODULES, "\uE9B0"), ACCOUNTS("Аккаунты", Tab.ACCOUNTS, "\uE7FD"),
        CONFIGS("Конфиги", Tab.CONFIGS, "\uE2C7"), STATISTICS("Статистика", null, "\uE24B"),
        GALLERY("Галерея", null, "\uE3F4"), HUD("HUD", Tab.HUD, "\uE30C");
        final String label;
        final Tab page;
        final String icon;
        Entry(String label, Tab page, String icon) { this.label = label; this.page = page; this.icon=icon; }
    }

    private static final Entry[] ORDER = Entry.values();
    static final int COUNT = ORDER.length;
    static Entry entry(int i) { return ORDER[i]; }

    private final int[] left = new int[COUNT], widths = new int[COUNT];
    private int y, height, end, right;

    /** All positions are in logical GUI pixels, using the same rounded metrics as the font. */
    void layout(int start, int right, int y, int height, int requestedPad, int requestedGap,
                int[] measured) {
        this.y = y;
        this.height = height;
        this.right = Math.max(start, right);
        int room = this.right - start, text = 0;
        for (int i = 0; i < COUNT; i++) text += measured[i];
        // Prioritize legible labels over decoration in a constrained viewport.
        int gap = Math.min(requestedGap, Math.max(0, room - text) / (COUNT - 1));
        int pad = Math.min(requestedPad, Math.max(0, room - text - (COUNT - 1) * gap) / (2 * COUNT));
        int x = start;
        int hud = COUNT - 1;
        int rest = room - Math.min(room, measured[hud]);
        int weight = text - measured[hud];
        for (int i = 0; i < COUNT; i++) {
            int w = measured[i] + 2 * pad;
            if (text > room) {
                // In an unusually small viewport reserve HUD, share remaining text space.
                if (i == hud) w = Math.min(room, measured[i]);
                else {
                    w = weight == 0 ? 0 : (int)((long)rest * measured[i] / weight);
                    rest -= w;
                    weight -= measured[i];
                }
            }
            left[i] = x;
            widths[i] = w;
            x += w;
            if (i + 1 < COUNT) x += gap;
        }
        end = x;
    }

    /** The approved Liquid header reserves a fixed design-width navigation area.
     * Weighted slice edges are cumulative, so the final edge is exact at every scale. */
    void layoutLiquid(int start, int end, int y, int height, int[] measured) {
        this.y=y;this.height=height;this.right=Math.max(start,end);this.end=this.right;
        int n=0;for(int v:measured)n+=Math.max(1,v);
        int sum=0,last=start;
        for(int i=0;i<COUNT;i++){sum+=Math.max(1,measured[i]);int next=start+(int)Math.round((this.right-start)*(sum/(double)n));
            left[i]=last;widths[i]=next-last;last=next;}
    }

    int x(int i) { return left[i]; }
    int width(int i) { return widths[i]; }
    int y() { return y; }
    int height() { return height; }
    int hintRoom(int gap) { return Math.max(0, right - end - gap); }
    boolean contains(int i, double px, double py) {
        return px >= x(i) && px < x(i) + width(i) && py >= y && py < y + height;
    }
}
