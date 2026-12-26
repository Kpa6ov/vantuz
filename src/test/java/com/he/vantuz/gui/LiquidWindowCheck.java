package com.he.vantuz.gui;

public final class LiquidWindowCheck {
    public static void main(String[] args) {
        int n=0;
        for(int w:new int[]{160,320,490,632,980,1264,1920})
            for(int h:new int[]{120,240,300,340,540,600,681,1080})
                for(float zoom:new float[]{.8f,1f,1.3f,Float.NaN}){
                    LiquidWindow s=new LiquidWindow();
                    var b=s.layout(w,h,1,zoom); check(b,w,h); n++;
                    s.begin(b.x()+2,b.y()+2,false); s.drag(100000,100000,zoom);
                    check(s.layout(w,h,1,zoom),w,h); n++;
                    s.cancel();s.begin(b.x()+b.w()-1,b.y()+b.h()-1,true);s.drag(-100000,-100000,zoom);
                    check(s.layout(w,h,1,zoom),w,h); n++;
                    s.reset();var c=s.layout(w,h,1,zoom);
                    check(c,w,h);if(!c.equals(b))throw new AssertionError("reset");n++;
                    s.begin(1,1,false); s.layout(w+1,h,1,zoom);if(s.captured())throw new AssertionError("resize capture");n++;
                }
        for (int[] dim : new int[][]{{980,600},{1264,681},{1280,720},{1920,1009},{1920,1080},{2560,1440},{3440,1440},{3840,2160}}) {
            for(int g=1;g<=Math.min(dim[0]/320,dim[1]/240);g++) {
                int w=(dim[0]+g-1)/g,h=(dim[1]+g-1)/g;
                LiquidWindow window=new LiquidWindow();
                var b=window.layout(w,h,g,1f);
                check(b,w,h);
                if (b.scale()!=LiquidWindow.defaultScale(w,h,g,1f))throw new AssertionError("chat");
                if (dim[1]>=1000 && h<=1000 && Math.abs(b.h()-.78*h)>1)throw new AssertionError(b);
                if (dim[1]<=720 && b.h()*g<Math.min(600,(h-8)*g)-g)throw new AssertionError("readability "+b);
                int x=b.x()+b.w(),y=b.y()+b.h();
                window.begin(x,y,true);window.drag(x-49,y-30,1);
                var smaller=window.layout(w,h,g,1);
                if(smaller.w()>=b.w() || Math.abs(smaller.x()-b.x())>1)throw new AssertionError("drag "+smaller);
                window.reset();
                if(!b.equals(window.layout(w,h,g,1)))throw new AssertionError("reset");
                if(window.layout(w,h,g,.8f).w()>=b.w() || window.layout(w,h,g,1.3f).w()<b.w())throw new AssertionError("zoom");
                n++;
            }
        }
        var actual=new LiquidWindow().layout(960,505,2,1);
        if(actual.h()!=394 || actual.w()!=643)throw new AssertionError(actual);
        System.out.println("LiquidWindowCheck "+n+" layouts/capture checks PASS");
    }
    private static void check(LiquidWindow.Bounds b,int w,int h){
        if(b.x()<0||b.y()<0||b.x()+b.w()>w||b.y()+b.h()>h||b.left(true)>b.left(false)||b.left(false)>b.details()||b.details()>b.x()+b.w()||b.atY(70)>b.y()+b.h())throw new AssertionError(b);
    }
}
