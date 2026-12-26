package com.he.vantuz.gui;

import java.util.List;

/** No game or OpenGL needed for panel geometry; numbers are logical GUI pixels. */
public class HudChromeCheck {
    static int checks;
    static void ok(boolean v,String m){checks++;if(!v)throw new AssertionError(m);}
    static void within(HudEditorChrome.Rect r,int w,int h,String tag) {
        ok(r.x()>=0&&r.y()>=0&&r.right()<=w&&r.bottom()<=h&&r.w()>0&&r.h()>0,tag+":"+r+" @"+w+"x"+h);
    }
    public static void main(String[] args) {
        int[][] dims={{1920,1009},{1264,681},{980,600},{854,480},{640,360},{320,240}};
        for(int[] source:dims)for(int scale=1;scale<=4;scale++) {
            int w=Math.max(320,(source[0]+scale-1)/scale),h=Math.max(240,(source[1]+scale-1)/scale);
            var positions=new HudEditorChrome();
            for(int i=0;i<36;i++) {
                boolean folded=(i&1)!=0;
                for(int[] size:new int[][]{{18,12},{154,44},{351,32},{1024,23},{70,240}}) {
                    var q=positions.layout(w,h,scale,folded,true,size[0],size[1]);
                    within(q.left(),w,h,"left");within(q.lens(),w,h,"lens");within(q.bar(),w,h,"toolbar");
                    ok(!q.left().overlaps(q.bar())&&!q.lens().overlaps(q.bar()),"toolbar occluded");
                    ok(!q.left().overlaps(q.lens()),"docks overlap");
                    ok(q.lens().w()>=Math.round(30*q.unit()),"lens too narrow "+q);
                    ok(q.lens().h()>=Math.round(14*q.unit()),"header clipped");
                    if(!q.folded())ok(q.logicalH()>=169,"unusable inspector "+q);
                    var f=HudEditorChrome.free(new HudEditorChrome.Rect(0,0,w,h),List.of(q.left(),q.bar(),q.lens()),size[0]/(double)size[1],3);
                    ok(!f.overlaps(q.left())&&!f.overlaps(q.lens())&&!f.overlaps(q.bar()),"focus occluded");
                    positions.move((i%3)==0,q,w,(i%6-1)*w/3d,(i/6-1)*h/3d);
                }
            }
        }
        System.out.println("PASS "+checks+" dock, resize, toolbar, lens and focus assertions");
    }
}

