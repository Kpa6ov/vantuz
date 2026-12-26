package com.he.vantuz.gui;

/** Exercise exact design-space positions and half-open hit cells, without starting an account or relay. */
public final class LiquidPagesCheck {
    private static int n;
    private static void test(boolean v,String m){if(!v)throw new AssertionError(m);n++;}
    public static void main(String[] args) {
        float[] scales={1f,.98f,.80f,.63f,.553333f,.49f,.31f,.218f};
        for(float u:scales) for(int x:new int[]{0,5,39}) for(int y:new int[]{0,4,91}) {
            var a=new LiquidPageLayout(x,y,u);
            int last=0;
            for(int i=0;i<4;i++){
                var b=a.homeButton(i);
                test(b.w()>0 && b.h()>0 && b.x()>=x && b.y()>=y,"home bounds");
                test(b.contains(b.x(),b.y())&&!b.contains(b.right(),b.bottom()-1),"left-inclusive");
                test(!b.contains(b.x(),b.bottom()) && !b.contains(b.x()-1,b.y()),"right/bottom exclusive");
                var near=b.clip(b.y()+1,b.bottom()-1);
                test(!near.contains(b.x(),b.y())&&!near.contains(b.x(),b.bottom()-1),"scissor crop");
                test(!b.clip(b.bottom()+1,b.bottom()+9).contains(b.x(),b.bottom()+1),"offscreen hit");
                test(i==0 || b.y()>last,"inter-button clearance");
                last=b.bottom();
            }
            // Real account manager bounds roster; extra synthetic rows stress scrolled layouts.
            for(int i=0;i<60;i++){
                var card=a.box(LiquidPageLayout.gridLeft(i),LiquidPageLayout.gridTop(i,200),296,200);
                test(card.x()>=x && card.right()<=a.box(0,0,980,600).right(),"card fits horizontally");
                if(i%3!=2)test(card.right()<a.box(LiquidPageLayout.gridLeft(i+1),LiquidPageLayout.gridTop(i+1,200),296,200).x(),"separate columns");
                var clipped=card.clip(y+a.dx(144),y+a.dx(535));
                if(clipped.h()>0)test(clipped.y()>=y+a.dx(144)&&clipped.bottom()<=y+a.dx(535),"exposed card");
            }
        }
        var a=new LiquidPageLayout(0,0,1);
        int[] yy={273,327,373,419};
        for(int i=0;i<4;i++){var b=a.homeButton(i);test(b.x()==347 && b.y()==yy[i] && b.w()==286,"home DOM alignment");}
        System.out.println("LiquidPagesCheck PASS "+n);
    }
}