package com.he.vantuz.gui;

/** Deterministic check of the actual native catalog coordinate/hit model (no display or game). */
public final class LiquidCatalogLayoutCheck {
    private static int assertions;
    private static void ok(boolean b,String why){assertions++;if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        String[] ids={"PlayerESP","ChestESP","StorageESP","Tracers","Freecam"};
        for(int i=0;i<ids.length;i++)ok(LiquidCatalogLayout.markSlot(ids[i])==i,"reference path for "+ids[i]);
        ok(LiquidCatalogLayout.markSlot("Unknown")==-1,"unknown module falls back to category");
        String sample="Обычный текст; второе предложение. ДлинноеСловоБезПробела🌟Продолжение";
        for(int width=2;width<=70;width++){
            var lines=LiquidCatalogLayout.wrapHint(sample,width,s->s.codePointCount(0,s.length()));
            ok(String.join("",lines).replace(" ","").equals(sample.replace(" ","")),"full hint, including punctuation and long words");
            for(String line:lines)ok(line.codePointCount(0,line.length())<=width&&!line.isEmpty()&&!Character.isLowSurrogate(line.charAt(0))&&!Character.isHighSurrogate(line.charAt(line.length()-1)),"hint fits and preserves codepoints");
        }
        var ref=new LiquidCatalogLayout(1,0,0,600,false);
        ok(ref.sidebar.equals(new LiquidCatalogLayout.Box(0,70,197,530)),"reference sidebar");
        ok(ref.list.equals(new LiquidCatalogLayout.Box(197,70,460,530)),"reference list");
        ok(ref.search.equals(new LiquidCatalogLayout.Box(218,133,420,37)),"reference search");
        ok(ref.row(0,0).equals(new LiquidCatalogLayout.Box(211,180,434,58)),"reference row");
        for (int[] screen:new int[][]{{980,600},{1264,681},{1920,1080},{854,480},{640,360},{320,240}}) {
            for(int gui=1;gui<=4;gui++)for(float zoom:new float[]{.80f,1f,1.30f})for(boolean collapsed:new boolean[]{false,true}){
                int w=(screen[0]+gui-1)/gui,h=(screen[1]+gui-1)/gui;
                float fit=Math.min(1f,Math.min(w/980f,h/600f));
                float scale=Math.min(fit,zoom*fit);
                int ox=(w-Math.round(980*scale))/2,oy=(h-Math.round(600*scale))/2;
                var l=new LiquidCatalogLayout(scale,ox,oy,Math.round(600*scale),collapsed);
                ok(l.sidebar.right()==l.list.x(),"shared left edge");
                ok(l.list.right()==ox+Math.round(657*scale),"shared right edge");
                ok(l.search.y()>=l.list.y()&&l.search.right()<=l.list.right(),"search stays inside");
                ok(l.active.bottom()<=l.search.y(),"filter/search disjoint");
                for(int count:new int[]{0,1,7,9,38,103}){
                    int max=l.maxScroll(count);ok(max>=0,"bounded scroll");
                    if(count>0)ok(l.row(count-1,max).bottom()<=l.items.bottom(),"last row reachable");
                    for(int i=0;i<count;i++){
                        var row=l.row(i,max);var clip=row.clip(l.items);ok(row.bottom()==l.row(i+1,max).y(),"no rounding drift");
                        ok(!row.has(row.right(),row.cy())&&!row.has(row.cx(),row.bottom()),"half-open boundaries");
                        if(clip.h()>0){ok(clip.y()>=l.items.y()&&clip.bottom()<=l.items.bottom(),"no scissor leak");
                            for(int bindW:new int[]{0,l.dp(16),l.dp(46),l.dp(512)}){
                                var p=l.parts(row,bindW);ok(p.icon().right()<=p.text().x()&&p.text().right()<=p.bind().x()&&p.bind().right()<=p.star().x()&&p.star().right()<=p.toggle().x()&&p.toggle().right()<=row.right(),"parts disjoint");
                                ok(p.labelWidth(true,l.dp(9))==p.text().w(),"bound key owns its exact gutter");
                                ok(p.labelWidth(false,l.dp(9))>=p.text().w()&&p.text().x()+p.labelWidth(false,l.dp(9))<=p.star().x(),"unbound row uses the extra space without covering star");
                                ok(p.at(p.star().cx(),p.star().cy())==LiquidCatalogLayout.Target.STAR,"star only");
                                ok(p.at(p.bind().cx(),p.bind().cy())==LiquidCatalogLayout.Target.BIND,"bind only");
                                ok(p.at(p.toggle().cx(),p.toggle().cy())==LiquidCatalogLayout.Target.SWITCH,"switch only");
                                ok(p.at(row.x(),row.cy())==LiquidCatalogLayout.Target.ROW,"row only");
                            }
                        }
                    }
                }
            }
        }
        System.out.println("LiquidCatalogLayoutCheck PASS "+assertions+" assertions");
    }
}
