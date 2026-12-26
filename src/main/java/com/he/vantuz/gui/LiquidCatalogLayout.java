package com.he.vantuz.gui;

/** One rounding origin for catalog draw, scissor and input. Units supplied by Screen are logical pixels. */
final class LiquidCatalogLayout {
    record Box(int x, int y, int w, int h) {
        int right() { return x+w; }
        int bottom() { return y+h; }
        int cx() { return x+w/2; }
        int cy() { return y+h/2; }
        boolean has(double px, double py) {return px>=x && px<right() && py>=y && py<bottom();}
        Box clip(Box other) {
            int nx=Math.max(x,other.x), ny=Math.max(y,other.y);
            return new Box(nx,ny,Math.max(0,Math.min(right(),other.right())-nx),Math.max(0,Math.min(bottom(),other.bottom())-ny));
        }
    }
    final float scale;
    final int x,y,rail;
    final Box sidebar, list, items, search, active, fold;
    LiquidCatalogLayout(float scale,int x,int y,int windowHeight,boolean collapsed) {
        this.scale=scale; this.x=x;this.y=y;rail=collapsed?68:197;
        sidebar=box(0,70,rail,600); list=box(rail,70,657,600);
        search=box(rail+21,133,638,170); active=box(540,90,637,120);
        fold=collapsed?box(15,86,53,115):box(149,86,184,115);
        int start=y+dp(180), bottom=y+windowHeight;
        items=new Box(x+dp(rail+14),start,x+dp(645)-(x+dp(rail+14)),Math.max(0,bottom-start));
    }
    int dp(double v){return (int)Math.round(v*scale);}
    Box box(double left,double top,double right,double bottom){
        int l=x+dp(left), t=y+dp(top);
        return new Box(l,t,Math.max(0,x+dp(right)-l),Math.max(0,y+dp(bottom)-t));
    }
    Box row(int index,int scroll) {
        int top=y+dp(180+index*58.0)-scroll, bottom=y+dp(180+(index+1)*58.0)-scroll;
        return new Box(items.x,top,items.w,Math.max(1,bottom-top));
    }
    int maxScroll(int count){return Math.max(0,dp(180+count*58.)-dp(180)-items.h);}
    // Slot order follows the approved SVG path atlas (0..4), independent of module registration order.
    static int markSlot(String id) {
        return switch(id){case "PlayerESP"->0;case "ChestESP"->1;case "StorageESP"->2;case "Tracers"->3;case "Freecam"->4;default->-1;};
    }
    static java.util.List<String> wrapHint(String hint,int width,java.util.function.ToIntFunction<String> measure){
        java.util.List<String> lines=new java.util.ArrayList<>();String line="";
        for(String word:hint.strip().split("\\s+")){
            String next=line.isEmpty()?word:line+" "+word;
            if(measure.applyAsInt(next)<=width){line=next;continue;}
            if(!line.isEmpty()){lines.add(line);line="";}
            if(measure.applyAsInt(word)<=width){line=word;continue;}
            for(int i=0;i<word.length();){
                int j=word.offsetByCodePoints(i,1);String ch=word.substring(i,j);
                if(!line.isEmpty()&&measure.applyAsInt(line+ch)>width){lines.add(line);line="";}
                line+=ch;i=j;
            }
        }
        if(!line.isEmpty())lines.add(line);
        return lines;
    }
    enum Target { ROW, STAR, BIND, SWITCH }
    record Parts(Box icon,Box text,Box bind,Box star,Box toggle) {
        int labelWidth(boolean bindVisible,int gap){
            return bindVisible?text.w():Math.max(0,star.x()-gap-text.x());
        }
        Target at(double x,double y){
            return star.has(x,y)?Target.STAR:bind.has(x,y)?Target.BIND:toggle.has(x,y)?Target.SWITCH:Target.ROW;
        }
    }
    Parts parts(Box row,int bindWidth){
        int right=row.right()-dp(12), cy=row.cy(), th=dp(21);
        Box toggle=new Box(right-dp(36),cy-th/2,dp(36),th);
        int sh=dp(24);
        Box star=new Box(toggle.x()-dp(11)-dp(21),cy-sh/2,dp(21),sh);
        int bw=Math.min(dp(58),Math.max(dp(20),bindWidth));
        Box bind=new Box(star.x()-dp(10)-bw,cy-dp(22)/2,bw,dp(22));
        Box icon=new Box(row.x+dp(12),cy-dp(34)/2,dp(34),dp(34));
        int left=icon.right()+dp(11);
        return new Parts(icon,new Box(left,row.y,Math.max(0,bind.x()-dp(9)-left),row.h),bind,star,toggle);
    }
}

