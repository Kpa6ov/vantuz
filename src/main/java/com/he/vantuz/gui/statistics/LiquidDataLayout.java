package com.he.vantuz.gui.statistics;

import java.util.Locale;

/** The CSS stage is 980×600. Round its edges, never individual advances. */
final class LiquidDataLayout {
    static final int[] PERIODS = {0, 7, 30};
    record Rect(int x,int y,int w,int h) {
        boolean contains(double px,double py) { return px>=x && px<x+w && py>=y && py<y+h; }
    }
    static Rect rect(int wx,int wy,float scale,int x,int y,int w,int h) {
        int l=Math.round(scale*x),t=Math.round(scale*y);
        return new Rect(wx+l,wy+t,Math.round(scale*(x+w))-l,Math.round(scale*(y+h))-t);
    }
    static int gridX(int slot) { return 30+(slot%3)*312; }
    static long count(CenterData.Counts c,int slot) {
        if(c==null)return -1;
        return switch(slot){case 0->c.fightCount();case 1->c.wins();case 2->c.losses();case 3->c.unknown();case 4->c.kills();case 5->c.deaths();default->throw new IllegalArgumentException("slot");};
    }
    static double winShare(long wins,long losses) {
        return wins<0||losses<0||(wins==0&&losses==0)?Double.NaN:wins/((double)wins+losses);
    }
    static String percent(double share) {
        return Double.isFinite(share)?String.format(Locale.ROOT,"%.2f%%",100*share).replace('.',','):"—";
    }
    static int[] crop(int sourceW,int sourceH,int targetW,int targetH) {
        if(sourceW<=0||sourceH<=0||targetW<=0||targetH<=0)throw new IllegalArgumentException("empty crop");
        int w=Math.max(1,Math.min(sourceW,(int)Math.round((double)sourceH*targetW/targetH)));
        int h=Math.max(1,Math.min(sourceH,(int)Math.round((double)sourceW*targetH/targetW)));
        return new int[]{(sourceW-w)/2,(sourceH-h)/2,w,h};
    }
}
