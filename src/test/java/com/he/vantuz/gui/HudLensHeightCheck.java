package com.he.vantuz.gui;

public class HudLensHeightCheck {
    private static int assertions;
    private static void ok(boolean v,String m){assertions++;if(!v)throw new AssertionError(m);}
    private static float scale(HudEditorChrome.Layout q,int lensH,int w,int h) {
        float u=q.unit();
        int padding=Math.max(2,Math.round(6*u));
        int header=Math.max(15,Math.round(21*u));
        return Math.min((q.lens().w()-2*padding)/(float)w,(lensH-header-padding)/(float)h);
    }
    public static void main(String[] args) {
        for(int[] d:new int[][]{{490,300,2},{960,505,2},{1920,1009,1},{632,341,2},{320,240,3}}) {
            var c=new HudEditorChrome();
            for(int[] box:new int[][]{{277,118},{100,30},{230,70},{360,46},{140,240},{566,120}}) {
                var q=c.layout(d[0],d[1],d[2],false,true,box[0],box[1]);
                int previousCap=Math.round(d[1]*.34f);
                int preferredH=Math.max(16,Math.round(22*q.unit()))+Math.max(Math.round(20*q.unit()),Math.round(box[1]*1.35f+8*q.unit()));
                ok(q.lens().h()<=Math.round(d[1]*.50f),"height more than half");
                if(preferredH<=previousCap)ok(q.lens().h()<=previousCap,"unneeded enlargement");
                int prevH=Math.min(previousCap,preferredH);
                float from=scale(q,prevH,box[0],box[1]),to=scale(q,q.lens().h(),box[0],box[1]);
                if(q.lens().h()>prevH)ok(to>from,"height enlargement without fit gain");
                if(d[0]==490&&d[1]==300&&box[0]==277) {
                    ok(q.lens().h()>previousCap,"tall 13-row widget not enlarged");
                    ok(to>from*1.35f,"insufficient gain "+from+"→"+to);
                    System.out.printf("490x300@2, 277x118: lens %dx%d (old height %d), fit %.3f -> %.3f (%+.1f%%)%n",
                            q.lens().w(),q.lens().h(),prevH,from,to,(to/from-1)*100);
                }
                ok(!q.left().overlaps(q.lens())&&!q.bar().overlaps(q.lens()),"panel overlap");
                ok(!q.compactLens(),"unexpected collapse");
            }
        }
        System.out.println("PASS "+assertions+" adaptive lens cap and fit checks");
    }
}

