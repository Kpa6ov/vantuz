package com.he.vantuz.gui;

import java.util.ArrayList;
import java.util.List;

/** Session chrome lives in screen coordinates, never in the saved HUD coordinate system. */
final class HudEditorChrome {
    record Rect(int x,int y,int w,int h) {
        int right(){return x+w;}
        int bottom(){return y+h;}
        boolean has(double px,double py){return px>=x && px<right() && py>=y && py<bottom();}
        boolean overlaps(Rect b){return w>0 && h>0 && b.w>0 && b.h>0 && x<b.right() && right()>b.x && y<b.bottom() && bottom()>b.y;}
        Rect inset(int n){return new Rect(x+n,y+n,Math.max(1,w-2*n),Math.max(1,h-2*n));}
    }
    // Keep ordinary word separators and composed text; never enqueue a partial surrogate.
    static String appendSearch(String current,String input) {
        final int limit=36;
        StringBuilder next=new StringBuilder(current);
        for(int i=0;i<input.length();) {
            int cp=input.codePointAt(i),size=Character.charCount(cp);
            i+=size;
            int type=Character.getType(cp);
            if(type==Character.CONTROL||type==Character.FORMAT||type==Character.SURROGATE
                    ||type==Character.LINE_SEPARATOR||type==Character.PARAGRAPH_SEPARATOR
                    ||(cp!=' '&&Character.isWhitespace(cp)))continue;
            if(next.length()+size>limit)break;
            next.appendCodePoint(cp);
        }
        return next.toString();
    }

    static final Rect EMPTY=new Rect(0,0,0,0);
    record Layout(Rect left,Rect lens,Rect bar,float unit,boolean folded,boolean compactLens) {
        int logicalH(){return Math.round(left.h/unit);}
    }
    private double leftX=0,leftY=0,lensX=1,lensY=1;

    Layout layout(int width,int height,int gui,boolean folded,boolean showLens,int contentW,int contentH) {
        width=Math.max(1,width);height=Math.max(1,height);
        float u=Math.clamp(1.9f/Math.max(1,gui),.79f,1.9f);
        u=Math.min(u,Math.max(.5f,height/250f));
        int pad=Math.max(2,Math.round(9*u)), g=Math.max(2,Math.round(4*u));
        int bw=Math.min(Math.max(1,width-2*g),Math.round(410*u)),bh=Math.min(height,Math.round(26*u));
        Rect bar=new Rect((width-bw)/2,Math.max(0,height-pad-bh),bw,bh);
        int bottom=Math.max(1,bar.y-g), usable=Math.max(1,bottom-2*pad);
        boolean fold=folded || usable<Math.ceil(170*u) || width<Math.ceil(160*u);
        int lw=Math.min(Math.max(1,width-2*pad),Math.round((fold?98:152)*u));
        int lh=Math.min(usable,Math.round((fold?25:Math.min(338,usable/u))*u));
        Rect left=dock(leftX,leftY,lw,lh,pad,width,bottom);
        Rect lens=EMPTY; boolean compact=false;
        if(showLens) {
            int header=Math.max(16,Math.round(22*u));
            int preferredW=Math.max(Math.round(112*u),Math.round(contentW*1.35f+12*u));
            int preferredH=Math.max(header+Math.round(20*u),header+Math.round(contentH*1.35f+8*u));
            int rw=Math.max(1,Math.min(Math.round(width*.63f),preferredW));
            // Tall, data-rich cards must remain readable at smaller GUI sizes.
            // Increase at most to half the screen and only while height limits the fit.
            int cap=Math.round(height*.34f);
            if(preferredH>cap) {
                int padding=Math.max(2,Math.round(6*u));
                int innerW=Math.max(1,rw-2*padding);
                int contentHeight=Math.max(1,contentH);
                int widthLimitedHeight=(int)Math.ceil((double)innerW*contentHeight/Math.max(1,contentW))
                        +Math.max(15,Math.round(21*u))+padding;
                cap=Math.max(cap,Math.min(Math.round(height*.50f),widthLimitedHeight));
            }
            int rh=Math.max(1,Math.min(usable,Math.min(cap,preferredH)));
            lens=dock(lensX,lensY,rw,rh,pad,width,bottom);
            if(lens.overlaps(left)) {
                Rect free=free(new Rect(pad,pad,Math.max(1,width-2*pad),usable),List.of(left),rw/(double)rh,g);
                int fw=Math.min(rw,free.w), fh=Math.min(rh,free.h);
                if(fw<Math.min(rw,Math.round(95*u)) || fh<header+8) {
                    compact=true; fw=Math.min(Math.round(96*u),free.w);fh=Math.min(header,free.h);
                }
                lens=new Rect(free.x+(int)Math.round((free.w-fw)*lensX),free.y+(int)Math.round((free.h-fh)*lensY),fw,fh);
            }
        }
        return new Layout(left,lens,bar,u,fold,compact);
    }

    private static Rect dock(double fx,double fy,int w,int h,int pad,int full,int bottom) {
        int x=Math.min(pad,Math.max(0,(full-w)/2)),y=Math.min(pad,Math.max(0,(bottom-h)/2));
        return new Rect(x+(int)Math.round(Math.max(0,full-w-2*x)*fx),y+(int)Math.round(Math.max(0,bottom-h-2*y)*fy),w,h);
    }
    void move(boolean lens,Layout layout,int width,double x,double y) {
        int pad=Math.max(2,Math.round(9*layout.unit)),g=Math.max(2,Math.round(4*layout.unit));
        Rect r=lens?layout.lens:layout.left;
        int tx=width-2*pad-r.w,ty=layout.bar.y-g-2*pad-r.h;
        if(tx>0){double v=Math.clamp((x-pad)/tx,0d,1d);if(lens)lensX=v;else leftX=v;}
        if(ty>0){double v=Math.clamp((y-pad)/ty,0d,1d);if(lens)lensY=v;else leftY=v;}
    }

    /** Largest unobstructed placement for a box with this aspect ratio. At most three blockers. */
    static Rect free(Rect bounds,List<Rect> blockers,double aspect,int gap) {
        ArrayList<Integer> xs=new ArrayList<>(List.of(bounds.x,bounds.right()));
        ArrayList<Integer> ys=new ArrayList<>(List.of(bounds.y,bounds.bottom()));
        ArrayList<Rect> occupied=new ArrayList<>();
        for(Rect b:blockers) {
            if(!bounds.overlaps(b))continue;
            int x=Math.max(bounds.x,b.x-gap), y=Math.max(bounds.y,b.y-gap);
            int r=Math.min(bounds.right(),b.right()+gap),d=Math.min(bounds.bottom(),b.bottom()+gap);
            occupied.add(new Rect(x,y,r-x,d-y));xs.add(x);xs.add(r);ys.add(y);ys.add(d);
        }
        Rect best=new Rect(bounds.x,bounds.y,1,1);double max=-1;
        aspect=Math.max(.001,aspect);
        for(int x:xs)for(int r:xs)if(r>x)for(int y:ys)for(int d:ys)if(d>y) {
            Rect c=new Rect(x,y,r-x,d-y);
            boolean ok=true;for(Rect b:occupied)if(c.overlaps(b)){ok=false;break;}
            if(ok) {
                double fit=Math.min(c.w/aspect,c.h);
                double score=fit*fit+1e-8*(double)c.w*c.h;
                if(score>max){best=c;max=score;}
            }
        }
        return best;
    }
}
