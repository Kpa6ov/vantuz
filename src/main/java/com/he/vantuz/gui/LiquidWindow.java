package com.he.vantuz.gui;

/** One fit transform in logical GUI coordinates; no game or configuration state. */
final class LiquidWindow {
    static final int W = 980, H = 600, HEADER = 70, DETAILS = 657;
    record Bounds(int x, int y, int w, int h, float scale) {
        int atX(int d) { return x + Math.round(d * scale); }
        int atY(int d) { return y + Math.round(d * scale); }
        int left(boolean collapsed) { return atX(collapsed ? 68 : 197); }
        int details() { return atX(DETAILS); }
        boolean contains(double px, double py) {
            return px >= x && py >= y && px < x+w && py < y+h;
        }
    }
    private double centerX = .5, centerY = .5;
    private float zoom = 1f;
    private Bounds bounds = new Bounds(0,0,1,1,1f/980);
    private int screenW, screenH;
    private double anchorX, anchorY;
    private Bounds start;
    private boolean resizing, moved;
    private static final float WINDOW_FRACTION = .78f;
    private int guiScale = 1;

    private static float limit(int width, int height) {
        return Math.max(.001f, Math.min(1.3f, Math.min((width-8f)/W, (height-8f)/H)));
    }

    private static float base(int width, int height, int guiScale) {
        // Keep one physical pixel per design pixel on small displays when space permits.
        float target = WINDOW_FRACTION * Math.min(width/(float)W, height/(float)H);
        return Math.min(limit(width, height), Math.max(1f/guiScale, target));
    }

    private static float factor(float value) {
        return Float.isFinite(value) ? Math.min(1.3f, Math.max(.8f, value)) : 1f;
    }

    static float defaultScale(int width, int height, int guiScale, float userScale) {
        return Math.min(limit(width, height), base(width, height, guiScale)*factor(userScale));
    }

    Bounds layout(int width, int height, int guiScale, float userScale) {
        if(width != screenW || height != screenH || this.guiScale != guiScale) {
            cancel(); screenW=width; screenH=height; this.guiScale=guiScale;
        }
        float fit = base(width, height, guiScale);
        float scale = Math.min(limit(width, height), fit*Math.max(.55f, factor(userScale)*zoom));
        int w=Math.max(1,Math.round(W*scale)), h=Math.max(1,Math.round(H*scale));
        int x=clamp((int)Math.round(centerX*width-w/2d),0,Math.max(0,width-w));
        int y=clamp((int)Math.round(centerY*height-h/2d),0,Math.max(0,height-h));
        return bounds=new Bounds(x,y,w,h,scale);
    }
    void reset() { centerX=centerY=.5; zoom=1f; cancel(); }
    void begin(double mx,double my,boolean resize) {
        start=bounds; anchorX=mx; anchorY=my; resizing=resize; moved=false;
    }
    boolean captured() { return start!=null; }
    boolean drag(double mx,double my,float userScale) {
        if(start==null) return false;
        if(!Double.isFinite(mx)||!Double.isFinite(my)) {cancel();return true;}
        double dx=mx-anchorX,dy=my-anchorY;
        if(Math.abs(dx)+Math.abs(dy)<.5&&!moved) return true;
        moved=true;
        if(resizing) {
            float maxFit=limit(screenW,screenH);
            float fit=base(screenW,screenH,guiScale);
            float factor=factor(userScale);
            float next=(float)Math.max(fit*.55,Math.min(maxFit,start.scale+(dx*W+dy*H)/(W*(double)W+H*(double)H)));
            zoom=next/(fit*factor);
            centerX=(start.x+W*next/2d)/Math.max(1,screenW);
            centerY=(start.y+H*next/2d)/Math.max(1,screenH);
        } else {
            centerX=(clamp((int)Math.round(start.x+dx),0,Math.max(0,screenW-start.w))+start.w/2d)/Math.max(1,screenW);
            centerY=(clamp((int)Math.round(start.y+dy),0,Math.max(0,screenH-start.h))+start.h/2d)/Math.max(1,screenH);
        }
        layout(screenW,screenH,guiScale,userScale);
        return true;
    }
    void cancel() { start=null; moved=false; }
    private static int clamp(int n,int min,int max) {return Math.max(min,Math.min(max,n));}
}
