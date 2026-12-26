package com.he.vantuz.gui;

import com.he.vantuz.gui.NameplateText.Rich;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Shared measurement and painting for the live label and editor. Semantic text is never tinted by the glass. */
public final class Nameplate {
    private Nameplate() {}
    /** Public module options; existing field switches remain independent of the selected mask. */
    public record Options(int mode, boolean prefix, boolean suffix, float scale) {
        public Options {
            mode=Math.clamp(mode,0,2);
            scale=Float.isFinite(scale)?Math.clamp(scale,.75f,1.25f):1f;
        }
    }

    public static final class Data {
        final NameplateText.Parts parts;
        final Integer ping; final Float health; final Double distance; final boolean friend;
        final float plateScale;
        public Data(String name,String prefix,Integer ping,Float health,Double distance,boolean friend) {
            this(example(name,prefix),ping,health,distance,friend,1f);
        }
        private Data(NameplateText.Parts parts,Integer ping,Float health,Double distance,boolean friend,float plateScale) {
            this.parts=parts;this.ping=ping!=null && ping>=0?ping:null;
            this.health=health!=null && Float.isFinite(health) && health>=0?health:null;
            this.distance=distance!=null && Double.isFinite(distance) && distance>=0?distance:null;
            this.friend=friend;this.plateScale=plateScale;
        }
        public static Data styled(String profileName,Text displayed,Text teamDecorated,Text tab,
                                  boolean showPrefix,Integer ping,Float health,Double distance,boolean friend) {
            return new Data(NameplateText.compose(profileName,displayed,teamDecorated,tab,showPrefix),ping,health,distance,friend,1f);
        }
        public static Data styled(String name,Text displayed,Text team,Text tab,Options options,
                                  Integer ping,Float health,Double distance,boolean friend) {
            var parts=NameplateText.compose(name,displayed,team,tab,options.prefix,options.suffix && options.mode!=2);
            return new Data(parts,options.mode==0?ping:null,health,options.mode!=2?distance:null,friend,options.scale);
        }
        private static NameplateText.Parts example(String name,String prefix) {
            var n=NameplateText.literal(name); var p=NameplateText.literal(prefix);
            var duplicate=NameplateText.split(p,n.plain); if(duplicate!=null)p=duplicate.before();
            if(p.substantive() && !Character.isWhitespace(p.plain.codePointBefore(p.plain.length())))p=p.plus(NameplateText.literal(" "));
            return new NameplateText.Parts(p,n,Rich.EMPTY);
        }
        public String name(){return parts.name().plain;}
        public String prefix(){return parts.before().plain;}
        public Integer ping(){return ping;}
        public Float health(){return health;}
        public Double distance(){return distance;}
        public boolean friend(){return friend;}
    }
    public static String tabPrefix(String name,String display) {
        var p=NameplateText.split(NameplateText.literal(display),name);return p==null?"":p.before().plain.strip();
    }
    enum Part {
        PING, DIVIDER, PREFIX, NAME, SUFFIX, HEART_ICON, HEALTH, DISTANCE;
        int color(boolean friend) {
            return switch(this){
                case PING -> 0xFF90F4AD;
                case HEART_ICON -> 0xFFFF778E;
                case DISTANCE -> 0xFFC7D2E7;
                case DIVIDER -> 0x36FFFFFF;
                case PREFIX,SUFFIX,NAME -> 0xFFFFFFFF;
                case HEALTH -> 0xFFFFFFFF;
            };
        }
    }
    record Ink(String text, OrderedText ordered, int width, int left, int top, int bottom) {
        static final Ink EMPTY=new Ink("",OrderedText.EMPTY,0,0,0,0);
    }
    record Run(Part part,int x,int width,Ink ink,int color) {
        String text(){return ink.text;}
    }
    public record Layout(int width,int height,float scale,int background,boolean friend,List<Run> runs,int inkTop,int inkBottom) {
        private static final Layout EMPTY=new Layout(0,0,1,0,false,List.of(),0,0);
    }
    private static Ink measure(TextRenderer tr,Rich text,float s) {
        if(text.empty())return Ink.EMPTY;
        var ordered=text.ordered(); int advance=tr.getWidth(ordered);
        // Resource packs can put ink above the vanilla 9px line or to the left of the pen.
        var box=tr.prepare(ordered,0,0,0xffffffff,false,false,0).getScreenRect();
        int left=box==null?0:Math.min(0,box.getLeft());
        int right=box==null?advance:Math.max(advance,box.getRight());
        int top=box==null?0:Math.min(0,box.getTop());
        int bottom=box==null?tr.fontHeight:Math.max(tr.fontHeight,box.getBottom());
        return new Ink(text.plain,ordered,(int)Math.ceil(Math.max(0,right-left)*s),left,top,bottom);
    }
    private static final Rich ELLIPSIS=NameplateText.literal("…");
    private static Ink fit(TextRenderer tr,Rich text,float s,int budget) {
        if(budget<=0 || text.empty())return Ink.EMPTY;
        Ink full=measure(tr,text,s);
        if(full.width<=budget)return full;
        // Test actual ink bounds; a custom font can give spaces negative advances.
        // The loop is bounded by the maximum source length. Return a fitting whole prefix,
        // never a split surrogate nor a glyph whose ink extends past the box.
        int lo=1, hi=text.plain.codePointCount(0,text.plain.length())-1; Ink best=Ink.EMPTY;
        while(lo<=hi) {
            int mid=(lo+hi)>>>1;int end=text.plain.offsetByCodePoints(0,mid);
            Ink candidate=measure(tr,text.slice(0,end).plus(ELLIPSIS),s);
            if(candidate.width<=budget){best=candidate;lo=mid+1;}else hi=mid-1;
        }
        if(best!=Ink.EMPTY)return best;
        Ink first=measure(tr,text.slice(0,text.plain.offsetByCodePoints(0,1)),s);
        return first.width<=budget?first:Ink.EMPTY;
    }
    private static final class Decoration {
        final Rich text;
        final List<NameplateText.Badge> badges;
        final Ink minimum;
        Decoration(TextRenderer tr,Rich text,float s) {
            this.text=text; badges=NameplateText.badgeRanges(text);
            minimum=measure(tr,NameplateText.badgeTail(text,badges,0,badges.size(),false),s);
        }
        Ink fit(TextRenderer tr,float s,int budget) {
            if(budget<=0 || text.empty())return Ink.EMPTY;
            Ink full=measure(tr,text,s);
            if(full.width<=budget)return full;
            if(badges.isEmpty())return Nameplate.fit(tr,text,s,budget);

            // Give badges priority over an optional rank's initial characters. If even
            // their compact form cannot fit, keep as many whole badges as the width allows.
            Ink best=minimum.width<=budget?minimum:Ink.EMPTY;
            if(best==Ink.EMPTY) {
                int lo=1,hi=badges.size()-1;
                while(lo<=hi) {
                    int mid=(lo+hi)>>>1;
                    Ink candidate=measure(tr,NameplateText.badgeTail(text,badges,0,mid,false),s);
                    if(candidate.width<=budget){best=candidate;lo=mid+1;}else hi=mid-1;
                }
                return best==Ink.EMPTY?Nameplate.fit(tr,text,s,budget):best;
            }
            // Prefer original boundary spacing (including spaces before the nickname).
            Ink spaced=measure(tr,NameplateText.badgeTail(text,badges,0,badges.size(),true),s);
            if(spaced.width<=budget)best=spaced;
            int lo=0,hi=text.plain.codePointCount(0,text.plain.length())-1;
            while(lo<=hi) {
                int mid=(lo+hi)>>>1;
                int cut=NameplateText.badgeBoundary(badges,text.plain.offsetByCodePoints(0,mid));
                Rich candidateText=text.slice(0,cut).plus(ELLIPSIS)
                        .plus(NameplateText.badgeTail(text,badges,cut,badges.size(),true));
                Ink candidate=measure(tr,candidateText,s);
                if(candidate.width<=budget){best=candidate;lo=mid+1;}else hi=mid-1;
            }
            return best;
        }
    }

    // Center ink identically to native Minecraft at an unscaled GUI font size.
    // Half a logical pixel at s=1 changes native atlas sampling at GUI scale 1.
    static float textY(int top,int height,int inkTop,int inkBottom,float scale) {
        float y=top+(height-(inkBottom-inkTop)*scale)*.5f-inkTop*scale;
        return scale==1f?Math.round(y):y;
    }
    public static Layout layout(TextRenderer tr, Data data,int opacity,float s,int maxWidth) {
        if(tr==null||data==null||data.parts.name().empty()||maxWidth<=0)return Layout.EMPTY;
        s=Float.isFinite(s)?Math.clamp(s,.25f,1.5f):1;
        // HTML reference: 9px insets and 7px gaps at 1920×1009, native GUI scale 2.
        int pad=Math.round(4.5f*s),gap=Math.round(3.5f*s),space=Math.round(1.75f*s),divider=2*gap+1;
        float small=s*.82f;
        int available=maxWidth-2*pad;
        Ink hp=data.health==null?Ink.EMPTY:measure(tr,NameplateText.literal(healthText(data.health)),s);
        Ink heart=hp.width>0?measure(tr,NameplateText.literal("♥"),s):Ink.EMPTY;
        int hpWidth=heart.width+space+hp.width+divider;
        Ink name=fit(tr,data.parts.name(),s,available-(hp.width>0?hpWidth:0));
        boolean health=hp.width>0 && name.width>0;
        if(name.width==0)name=fit(tr,data.parts.name(),s,available);
        if(name.width==0)return Layout.EMPTY;
        int budget=available-name.width-(health?hpWidth:0);
        var before=new Decoration(tr,data.parts.before(),s);var after=new Decoration(tr,data.parts.after(),s);
        int suffixReserve=after.minimum.width<=budget?after.minimum.width:0;
        Ink prefix=before.fit(tr,s,Math.min(Math.max(Math.round(112*s),before.minimum.width),budget-suffixReserve));
        budget-=prefix.width;
        Ink suffix=after.fit(tr,s,Math.min(Math.max(Math.round(80*s),suffixReserve),budget));
        budget-=suffix.width;
        Ink meters=data.distance==null?Ink.EMPTY:measure(tr,NameplateText.literal(Math.round(data.distance)+"m"),small);
        int distanceGap=health?gap:divider;
        boolean distance=meters.width>0 && meters.width+distanceGap<=budget;
        if(distance)budget-=meters.width+distanceGap;
        Ink ping=data.ping==null?Ink.EMPTY:measure(tr,NameplateText.literal(data.ping+"ms"),small);
        boolean latency=ping.width>0 && ping.width+divider<=budget;
        var row=new ArrayList<Run>(10);int x=pad;
        if(latency){
            row.add(new Run(Part.PING,x,ping.width,ping,Part.PING.color(false)));x+=ping.width;
            row.add(new Run(Part.DIVIDER,x+gap,1,Ink.EMPTY,Part.DIVIDER.color(false)));x+=divider;
        }
        if(prefix.width>0){row.add(new Run(Part.PREFIX,x,prefix.width,prefix,-1));x+=prefix.width;}
        row.add(new Run(Part.NAME,x,name.width,name,0xffffffff));x+=name.width;
        if(suffix.width>0){row.add(new Run(Part.SUFFIX,x,suffix.width,suffix,-1));x+=suffix.width;}
        if(health||distance){row.add(new Run(Part.DIVIDER,x+gap,1,Ink.EMPTY,Part.DIVIDER.color(false)));x+=divider;}
        if(health){
            row.add(new Run(Part.HEART_ICON,x,heart.width,heart,Part.HEART_ICON.color(false)));x+=heart.width+space;
            row.add(new Run(Part.HEALTH,x,hp.width,hp,Part.HEALTH.color(false)));x+=hp.width;
        }
        if(distance){if(health)x+=gap;row.add(new Run(Part.DISTANCE,x,meters.width,meters,Part.DISTANCE.color(false)));x+=meters.width;}
        int top=0,bottom=tr.fontHeight;
        for(var r:row){top=Math.min(top,r.ink.top);bottom=Math.max(bottom,r.ink.bottom);}
        int height=Math.max(Math.round(13.5f*s),(int)Math.ceil((bottom-top+2)*s));
        int alpha=Math.round(Math.clamp(opacity,0,100)*255f/100);
        return new Layout(x+pad,height,s,alpha<<24,data.friend,List.copyOf(row),top,bottom);
    }
    private static String healthText(double number) {
        long tenths=Math.round(number*10);
        if(tenths==0&&number>0)return "<0.1";
        if(tenths%10==0)return Long.toString(tenths/10);
        return tenths/10+"."+tenths%10;
    }
    public static void draw(DrawContext ctx,TextRenderer tr,Layout layout,int centerX,int bottom) {
        if(layout==null||layout.height==0)return;
        int left=centerX-layout.width/2, top=bottom-layout.height;
        float s=layout.scale,opacity=(layout.background>>>24)/255f;
        if(opacity>0) LiquidSurface.drawCompact(ctx,left,top,layout.width,layout.height,Math.round(4*s),opacity);
        float y=textY(top,layout.height,layout.inkTop,layout.inkBottom,s);
        for(Run run:layout.runs) {
            int x=left+run.x;
            switch(run.part) {
                case DIVIDER -> {int h=Math.round(6.5f*s),dy=top+(layout.height-h)/2;ctx.fill(x,dy,x+1,dy+h,run.color);}
                default -> {
                    var m=ctx.getMatrices();m.pushMatrix();
                    try {
                        boolean small=run.part==Part.PING || run.part==Part.DISTANCE;
                        float glyphScale=small?s*.82f:s;
                        float baseline=small?textY(top,layout.height,run.ink.top,run.ink.bottom,glyphScale):y;
                        m.translate(x-run.ink.left*glyphScale,baseline);m.scale(glyphScale,glyphScale);
                        ctx.drawText(tr,run.ink.ordered,0,0,run.color,false);
                    } finally {m.popMatrix();}
                }
            }
        }
    }
}
