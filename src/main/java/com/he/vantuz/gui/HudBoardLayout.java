package com.he.vantuz.gui;

/** View only. The clip is in GUI coordinates; the content is the real (unzoomed) HUD. */
record HudBoardLayout(int x,int y,int w,int h,double ox,double oy,double scale,int screenW,int screenH) {
    private static final int GRID_STEP=4;
    private static final double MIN_ZOOM=.08, MAX_ZOOM=4;

    static HudBoardLayout of(LiquidWindow.Bounds win,int sw,int sh) {
        int x=win.atX(30), y=win.atY(149);
        return new View().layout(x,y,win.atX(950)-x,win.atY(533)-y,sw,sh);
    }

    static int grid(int position) { return Math.round(position/(float)GRID_STEP)*GRID_STEP; }

    /** Quantize the displacement, not both pointer endpoints. Keeps fractional initial grabs stationary. */
    static int dragDelta(double grabbed,double current) { return (int)Math.round(current-grabbed); }

    /** Thin only what is drawn; snapping always uses the 4 GUI-pixel lattice above. */
    static int visibleGridStep(double pixelsPerHudUnit) {
        int step=GRID_STEP;
        if (!(pixelsPerHudUnit>0) || !Double.isFinite(pixelsPerHudUnit)) return step;
        while (step*pixelsPerHudUnit<33 && step<1<<29) step*=2;
        return step;
    }

    boolean inViewport(double px,double py) { return px>=x && py>=y && px<x+(double)w && py<y+(double)h; }
    boolean inside(double px,double py) {
        return inViewport(px,py) && px>=ox && py>=oy && px<screenX(screenW) && py<screenY(screenH);
    }
    double realX(double x) { return (x-ox)/scale; }
    double realY(double y) { return (y-oy)/scale; }
    double screenX(double real) { return ox+real*scale; }
    double screenY(double real) { return oy+real*scale; }
    private double midX() { return x+w*.5; }
    private double midY() { return y+h*.5; }

    /** Per-screen, session-only camera. No Module, settings, game globals or undo dependencies. */
    static final class View {
        private boolean fitted=true;
        private double zoom=1, centerX=.5, centerY=.5; // normalized real HUD point under viewport center

        HudBoardLayout layout(int x,int y,int w,int h,int sw,int sh) {
            w=Math.max(w,1); h=Math.max(h,1); sw=Math.max(sw,1); sh=Math.max(sh,1);
            double s=fitted?Math.min(w/(double)sw,h/(double)sh):zoom;
            double ox=fitted?x+Math.max(0,(w-sw*s)*.5):x+w*.5-centerX*sw*s;
            double oy=fitted?y+Math.max(0,(h-sh*s)*.5):y+h*.5-centerY*sh*s;
            return new HudBoardLayout(x,y,w,h,ox,oy,s,sw,sh);
        }

        void fit() { fitted=true; }
        void oneToOne(HudBoardLayout b) { anchored(b,b.midX(),b.midY(),1); }

        void zoomAt(HudBoardLayout b,double px,double py,double factor) {
            if (!(factor>0) || !Double.isFinite(factor) || !b.inViewport(px,py)) return;
            anchored(b,px,py,Math.clamp(b.scale*factor,MIN_ZOOM,MAX_ZOOM));
        }

        private void anchored(HudBoardLayout b,double px,double py,double s) {
            double rx=b.realX(px), ry=b.realY(py);
            set(b,rx+(b.midX()-px)/s,ry+(b.midY()-py)/s,s);
        }

        void pan(HudBoardLayout b,double dx,double dy) {
            if (!Double.isFinite(dx) || !Double.isFinite(dy) || (dx==0 && dy==0)) return;
            set(b,b.realX(b.midX()-dx),b.realY(b.midY()-dy),b.scale);
        }

        /** Center the whole selected rectangle in the caller's unobstructed area (not behind a panel). */
        void focus(HudBoardLayout b,double realX,double realY,double realW,double realH,
                   int freeX,int freeY,int freeW,int freeH) {
            double l=Math.max(b.x,freeX), t=Math.max(b.y,freeY);
            double r=Math.min(b.x+(double)b.w,freeX+(double)freeW), bottom=Math.min(b.y+(double)b.h,freeY+(double)freeH);
            if (!(r>l && bottom>t && realW>0 && realH>0)) return;
            double s=Math.min(3,Math.min((r-l)*.90/realW,(bottom-t)*.90/realH));
            // Fitting the entire selection takes precedence over the manual wheel minimum.
            set(b,realX+realW*.5+(b.midX()-(l+r)*.5)/s,
                    realY+realH*.5+(b.midY()-(t+bottom)*.5)/s,s);
        }

        private void set(HudBoardLayout b,double realCenterX,double realCenterY,double s) {
            if (!Double.isFinite(realCenterX) || !Double.isFinite(realCenterY) || !(s>0) || !Double.isFinite(s)) return;
            fitted=false; zoom=s; centerX=realCenterX/b.screenW; centerY=realCenterY/b.screenH;
        }
    }
}
