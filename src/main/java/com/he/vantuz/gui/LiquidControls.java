package com.he.vantuz.gui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Glass UI primitives in logical screen pixels. Tracks are clipped, not reallocated as they animate. */
public final class LiquidControls {
    private LiquidControls() {}
    public static final int LINE=0x26e4f2ff, DIM=0xffc7d4e5, INK=0xff101923;

    public static final class Motion {
        private float start,end;
        private long began;
        public Motion(boolean initial){start=end=initial?1f:0f;}
        public float at(boolean value,long nowNs,int durationMs){
            float next=value?1f:0f;
            if(durationMs<=0){start=end=next;began=nowNs;return next;}
            float v=sample(nowNs,durationMs);
            if(end!=next){start=v;end=next;began=nowNs;v=sample(nowNs,durationMs);}
            return v;
        }
        private float sample(long now,int ms){
            if(ms<=0||start==end)return end;
            float t=(float)Math.max(0,Math.min(1,(now-began)/(ms*1e6)));
            float inv=1-t;return end+(start-end)*inv*inv*inv;
        }
    }
    public static void toggle(DrawContext c,int x,int y,int w,int h,float phase,boolean hover,boolean pressed,boolean enabled) {
        if(w<=0||h<=1)return;
        float t=Math.max(0,Math.min(1,phase));int accent=enabled?Theme.ACCENT:Theme.alpha(DIM,100);
        int track=Theme.mix(hover?0x47ffffff:0x32ffffff,accent,t);
        Theme.pill(c,x,y,w,h,track);Theme.hairline(c,x,y,w,h,h/2,1,LINE);
        float d=h*.69f,extra=d*(float)Math.sin(t*Math.PI)*.34f+(pressed?d*.10f:0);
        float center=x+h*.5f+(w-h)*t;float cy=y+h*.5f;
        int left=Math.round(Math.max(x+h*.11f,center-(d+extra)*.5f));
        int right=Math.round(Math.min(x+w-h*.11f,center+(d+extra)*.5f));
        int fill=Theme.mix(enabled?0xffeef3ff:0x99eef3ff,INK,t);
        // A stretched knob is a capsule. A single flat span and two invariant endcaps
        // avoid creating a family of width-keyed textures while the knob moves.
        float rr=d*.5f, lx=Math.min(left+rr,(left+right)*.5f), rx=Math.max(right-rr,lx);
        Theme.circle(c,lx,cy,rr,fill);Theme.circle(c,rx,cy,rr,fill);
        if(rx>lx)c.fill(Math.round(lx),Math.round(cy-rr),Math.round(rx),Math.round(cy+rr),fill);
    }
    public static void slider(DrawContext c,int x,int y,int w,int h,float ratio,boolean focus,boolean enabled){
        if(w<=0||h<=0)return;float t=Math.max(0,Math.min(1,ratio));
        int right=x+Math.round(w*t);
        Theme.pill(c,x,y,w,h,0x44ffffff);
        if(right>x){c.enableScissor(x,y,right,y+h);try{Theme.pill(c,x,y,w,h,enabled?Theme.ACCENT:Theme.alpha(DIM,110));}finally{c.disableScissor();}}
        float r=Math.max(1,h*1.45f);Theme.circle(c,right,y+h*.5f,r*(focus?1.65f:1.45f),Theme.alpha(Theme.ACCENT,focus?110:52));
        Theme.circle(c,right,y+h*.5f,r,enabled?0xfff8fbff:0xff9fa9b2);
    }
    public static void button(DrawContext c,TextRenderer tr,int x,int y,int w,int h,int radius,String title,boolean primary,boolean hover,boolean pressed,boolean focus,boolean enabled){
        if(w<=0||h<=0)return;
        int bg=primary?Theme.ACCENT:0x12ffffff;
        if(!enabled)bg=0x0affffff;else if(pressed)bg=Theme.mix(bg,0xff0a1020,.20f);else if(hover)bg=Theme.mix(bg,0xffedf5ff,primary?.10f:.14f);
        Theme.rounded(c,x,y,w,h,radius,bg);
        Theme.hairline(c,x,y,w,h,radius,focus?2:1,focus?Theme.ACCENT:LINE);
        int ink=enabled?(primary?contrast(Theme.ACCENT):Theme.TEXT):Theme.alpha(DIM,110);
        UiFont.CENTER_12.drawCenteredY(c,tr,UiFont.CENTER_12.trim(tr,title,Math.max(0,w-h/2)),x+w/2,y+h/2,ink);
    }
    public static int contrast(int argb) {
        double r=linear((argb>>>16)&255),g=linear((argb>>>8)&255),b=linear(argb&255);
        return .2126*r+.7152*g+.0722*b>.185?0xff070e17:0xfff8fbff;
    }
    private static double linear(int c){double s=c/255.;return s<=.04045?s/12.92:Math.pow((s+.055)/1.055,2.4);}
}
