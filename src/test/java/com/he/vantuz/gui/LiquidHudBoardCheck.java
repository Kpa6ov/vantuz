package com.he.vantuz.gui;

/** Real HUD projection, letterbox rejection, resize and reference coordinates; no game state. */
public final class LiquidHudBoardCheck {
    private static void near(double a,double b) {if(Math.abs(a-b)>1e-8)throw new AssertionError(a+" != "+b);}
    public static void main(String[] args) {
        int count=0;
        var ref=HudBoardLayout.of(new LiquidWindow.Bounds(0,0,980,600,1),980,600);
        assert ref.x()==30 && ref.y()==149 && ref.w()==920 && ref.h()==384;
        var sheet=new LiquidWindow();
        int[][] windows={{980,600,1},{1264,681,2},{1920,1080,2},{320,240,1},{1279,719,3},{342,245,1}};
        for(var window:windows) for(float zoom:new float[]{.8f,1f,1.3f}) {
            int sw=Math.ceilDiv(window[0],window[2]),sh=Math.ceilDiv(window[1],window[2]);
            var b=HudBoardLayout.of(sheet.layout(sw,sh,window[2],zoom),sw,sh);
            assert b.x()>=0 && b.y()>=0 && b.x()+b.w()<=sw && b.y()+b.h()<=sh;
            for(double x:new double[]{0, .5,3.8,sw/2d,sw-.001})
                for(double y:new double[]{0, .5,2.4,sh/2d,sh-.001}) {
                    double px=b.ox()+x*b.scale(),py=b.oy()+y*b.scale();
                    assert b.inside(px,py); near(b.realX(px),x);near(b.realY(py),y);count++;
                }
            assert !b.inside(b.ox()-.1,b.oy()) && !b.inside(b.ox(),b.oy()-.1);
            assert !b.inside(b.ox()+sw*b.scale(),b.oy()) && !b.inside(b.ox(),b.oy()+sh*b.scale());
        }
        for(int p=-8192;p<=8192;p++) {int q=HudBoardLayout.grid(p);assert q%4==0 && Math.abs(p-q)<=2;count++;}
        count+=cameraChecks();
        System.out.println("HUD board PASS "+count+" projection, grid and session-camera cases.");
    }

    private static void require(boolean value,String what) {if(!value)throw new AssertionError(what);}
    private static final class Frame {
        int x=13,y=7,w,h,sw,sh;
        final HudBoardLayout.View view=new HudBoardLayout.View();
        Frame(int w,int h,int sw,int sh){this.w=w;this.h=h;this.sw=sw;this.sh=sh;}
        HudBoardLayout b(){return view.layout(x,y,w,h,sw,sh);}
    }

    private static int cameraChecks() {
        int count=0;
        var random=new java.util.Random(0x282612L);
        for(int[] d:new int[][]{{1920,1009,1920,1009},{493,327,980,600},{604,315,632,341},
                {317,151,341,240},{703,389,960,540},{29,19,321,240}}) {
            Frame f=new Frame(d[0],d[1],d[2],d[3]);
            HudBoardLayout initial=f.b();
            for(int i=0;i<180;i++) {
                HudBoardLayout a=f.b();
                double px=f.x+random.nextDouble()*f.w,py=f.y+random.nextDouble()*f.h;
                double rx=a.realX(px), ry=a.realY(py);
                double mult=i%7==0?100:i%5==0?.001:.7+random.nextDouble();
                f.view.zoomAt(a,px,py,mult);
                HudBoardLayout b=f.b();
                near(b.screenX(rx),px); near(b.screenY(ry),py);
                near(b.scale(),Math.clamp(a.scale()*mult,.08,4));
                require(b.inViewport(px,py) && !b.inViewport(f.x+f.w,f.y),"clip half-open");
                double dx=random.nextDouble()*96-48,dy=random.nextDouble()*96-48;
                f.view.pan(b,dx,dy); HudBoardLayout c=f.b();
                near(c.screenX(rx),px+dx); near(c.screenY(ry),py+dy);
                double grabbed=c.realX(px),delta=7.49;
                require(HudBoardLayout.dragDelta(grabbed,c.realX(px))==0,"fractional grab moved widget");
                require(HudBoardLayout.dragDelta(grabbed,c.realX(px+delta*c.scale()))==7,"wrong inverse drag");
                require(HudBoardLayout.dragDelta(grabbed,c.realX(px-.49*c.scale()))==0,"subpixel crossing moved widget");
                require(HudBoardLayout.dragDelta(grabbed,c.realX(px-7.9*c.scale()))==-8,"negative inverse drag");
                double sx=c.screenX(f.sw*.4), sy=c.screenY(f.sh*.7);
                near(c.realX(sx),f.sw*.4); near(c.realY(sy),f.sh*.7);
                require(c.inside(sx,sy)==c.inViewport(sx,sy),"HUD hit ignores viewport clip");
                f.view.oneToOne(c); HudBoardLayout one=f.b();
                near(one.scale(),1); near(one.realX(f.x+f.w*.5),c.realX(f.x+f.w*.5));
                near(one.realY(f.y+f.h*.5),c.realY(f.y+f.h*.5));
                f.view.pan(one,Double.NaN,0);f.view.zoomAt(one,px,py,Double.NaN);
                f.view.zoomAt(one,f.x-2,py,2);require(f.b().equals(one),"invalid wheel or pan changed view");
                count++;
            }
            int fx=f.x+f.w/3,fy=f.y+f.h/5,fw=Math.max(1,f.w/2),fh=Math.max(1,f.h/3);
            int rw=Math.max(1,f.sw/9),rh=Math.max(1,f.sh/10);
            for(int wx:new int[]{0,f.sw-rw})for(int wy:new int[]{0,f.sh-rh}){
                f.view.focus(f.b(),wx,wy,rw,rh,fx,fy,fw,fh);HudBoardLayout b=f.b();
                require(b.screenX(wx)>=fx && b.screenY(wy)>=fy
                    && b.screenX(wx+rw)<=fx+fw && b.screenY(wy+rh)<=fy+fh,"obstructed corner focus");
                near(b.screenX(wx+rw*.5),fx+fw*.5);near(b.screenY(wy+rh*.5),fy+fh*.5);
                count++;
            }
            HudBoardLayout s=f.b();
            double cx=s.realX(f.x+f.w*.5)/f.sw, cy=s.realY(f.y+f.h*.5)/f.sh;
            f.w+=61; f.h+=23; f.sw+=211;f.sh+=113;
            HudBoardLayout resized=f.b();near(resized.realX(f.x+f.w*.5)/f.sw,cx);
            near(resized.realY(f.y+f.h*.5)/f.sh,cy);near(resized.scale(),s.scale());
            f.w-=61;f.h-=23;f.sw-=211;f.sh-=113;
            f.view.fit();require(initial.equals(f.b()),"fit did not restore exact origin");
            count++;
        }
        for(double z:new double[]{.08,.1,.25,.5,.75,1,1.15,1.5,2,3,4})for(int gui=1;gui<=4;gui++) {
            double px=z*gui;
            int step=HudBoardLayout.visibleGridStep(px);
            require(step%4==0 && (step&(step-1))==0 && step*px>=33
                    && (step==4 || step*.5*px<33),"adaptive integer grid");
            for(int p=-19;p<19;p++)require(Math.abs(HudBoardLayout.grid(p)-p)<=2,"camera affected snap");
            count++;
        }
        return count;
    }
}
