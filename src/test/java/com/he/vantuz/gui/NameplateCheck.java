package com.he.vantuz.gui;

import com.he.vantuz.gui.Nameplate.Data;
import com.he.vantuz.gui.Nameplate.Layout;
import com.he.vantuz.gui.Nameplate.Part;
import com.he.vantuz.module.extras.Nametags;
import com.he.vantuz.setting.Setting;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Native glyph metrics are exercised in-game. Here a deterministic metrics fixture covers overhangs, height and budgets. */
public final class NameplateCheck {
    private NameplateCheck() {}
    private static final StyleSpriteSource.Font PACK=new StyleSpriteSource.Font(Identifier.of("qa","voice"));
    private static final TextRenderer METRICS=new TextRenderer(null) {
        @Override public int getWidth(OrderedText text) {
            int[] n={0};text.accept((i,s,cp)->{n[0]+=(s.getFont().equals(PACK)?11:cp==' '?4:6)+(s.isBold()?1:0);return true;});return n[0];
        }
        @Override public GlyphDrawable prepare(OrderedText text,float x,float y,int color,boolean shadow,boolean track,int bg) {
            int w=getWidth(text);boolean[] custom={false};
            text.accept((i,s,cp)->{custom[0]|=s.getFont().equals(PACK);return true;});
            ScreenRect box=custom[0]?new ScreenRect(-1,-6,w+2,20):new ScreenRect(0,0,w,9);
            return new GlyphDrawable(){public void draw(GlyphDrawer ignored){}public ScreenRect getScreenRect(){return box;}};
        }
    };
    public static void main(String[] args) {
        settings();Theme.Preset old=Theme.preset;int accent=Theme.accentOverride;
        try {
            labels();styled();badgeTruncation();compactModes();
            Layout full=Nameplate.layout(METRICS,new Data("Tulipeni","VIP",31,20f,3.7,false),82,1,320);
            assert full.height()==14 && full.background()>>>24==209 && full.runs().size()==8:full;
            assert text(full,Part.PING).equals("31ms") && text(full,Part.DISTANCE).equals("4m");
            assert text(full,Part.HEART_ICON).equals("♥") && text(full,Part.HEALTH).equals("20");
            assert text(full,Part.NAME).equals("Tulipeni") && text(full,Part.PREFIX).equals("VIP ");
            int count=matrix();
            System.out.printf("NameplateCheck: %d budget/scale/field combinations, native style/source and RGB/font checks passed; reference fixture %dx%d.%n",count,full.width(),full.height());
        } finally {Theme.setPreset(old);if(accent!=0)Theme.setAccent(accent);}
    }
    private static void settings() {
        Nametags source=new Nametags();
        assert source.range.get()==64 && source.health.get() && source.distance.get() && source.ping.get() && source.prefix.get() && source.plateOpacity.get()==82;
        assert !source.isEnabled() && !source.labelsPlayer(null) && source.nameplate(null)==null;
        source.plateOpacity.set(-5d);assert source.plateOpacity.get()==0;
        source.plateOpacity.set(150d);assert source.plateOpacity.get()==100;
        source.plateOpacity.set(47d);source.range.set(80d);source.health.set(false);source.distance.set(false);source.ping.set(false);source.prefix.set(false);
        var copy=new Nametags();for(Setting<?> s:source.settings.all())copy.settings.get(s.name).fromJson(s.toJson());
        assert copy.range.get()==80 && !copy.health.get() && !copy.distance.get() && !copy.ping.get() && !copy.prefix.get() && copy.plateOpacity.get()==47;
        var legacy=new Nametags();for(String key:new String[]{"Range","Health","Distance"})legacy.settings.get(key).fromJson(source.settings.get(key).toJson());
        assert legacy.range.get()==80 && !legacy.health.get() && !legacy.distance.get() && legacy.ping.get() && legacy.prefix.get() && legacy.plateOpacity.get()==82;
    }
    private static void labels() {
        assert Nameplate.tabPrefix("Ник","§6[Гость] §rНИК ★").equals("[Гость]");
        assert Nameplate.tabPrefix("Nick","Nick | Admin").isEmpty();
        assert Nameplate.tabPrefix("Nick","Account Alias").isEmpty();
        assert Nameplate.tabPrefix("Nick","[A] Nickname").isEmpty();
        assert Nameplate.tabPrefix("Bob","Bobcat Bob").equals("Bobcat");
        assert Nameplate.tabPrefix("Bob","one Bob two Bob").isEmpty();
        Data noFields=new Data("Игрок","Игрок",-1,Float.NaN,Double.POSITIVE_INFINITY,false);
        assert noFields.prefix().isEmpty() && noFields.ping()==null && noFields.health()==null && noFields.distance()==null;
        assert Nameplate.layout(METRICS,noFields,82,1,400).runs().size()==1;
        Data extra=new Data("Игрок","§a[Мастер]\nИгрок",0,23.5f,0d,true);
        Layout measured=Nameplate.layout(METRICS,extra,82,1,400);
        assert text(measured,Part.PREFIX).equals("[Мастер] ") && text(measured,Part.HEALTH).equals("23.5") && measured.friend();
        assert Nameplate.layout(METRICS,null,82,1,400).height()==0;
        assert Nameplate.layout(METRICS,noFields,82,1,0).width()==0;
        assert Nameplate.layout(METRICS,new Data("","",10,4f,3d,false),82,1,400).width()==0;
        assert Nameplate.layout(METRICS,noFields,0,1,400).background()==0;
        assert Nameplate.layout(METRICS,noFields,900,1,400).background()>>>24==255;
    }
    private static void compactModes() {
        Nametags source=new Nametags();
        assert source.nameplateMode.index()==0 && !source.serverSuffix.get() && source.nameplateScale.get()==100;
        for(int i=55;i<=140;i++) {
            double expected=5d*Math.round(Math.clamp(i,75,125)/5d);
            source.nameplateScale.set((double)i);assert source.nameplateScale.get()==expected;
            source.nameplateScale.fromJson(new com.google.gson.JsonPrimitive(i));assert source.nameplateScale.get()==expected;
        }
        source.nameplateScale.set(85d);source.nameplateScale.set(Double.NaN);
        assert source.nameplateScale.get()==85;
        var k=new OverheadEditorLayout(980,600,1,1);
        for(int i=0;i<k.plateScale.w();i++) {
            OverheadEditorLayout.drag(source.nameplateScale,k.plateScale,k.plateScale.x()+i);
            assert source.nameplateScale.get()%5==0;
        }
        source.nameplateScale.set(100d);
        var rank=Text.literal("VIP ").setStyle(Style.EMPTY.withColor(0x72ceff));
        for(int rgb:new int[]{0xff6666,0x33ff66,0xffdb66}){
            var icon=Text.literal("\uE011").setStyle(Style.EMPTY.withFont(PACK).withColor(rgb));
            var team=Text.empty().append(rank.copy()).append("Birch").append(Text.literal(" 144pts").append(icon).append("tail"));
            for(boolean suffix:new boolean[]{false,true})for(boolean pref:new boolean[]{false,true})for(int mode=0;mode<3;mode++) {
                source.nameplateMode.set(source.nameplateMode.modes()[mode]);
                source.serverSuffix.set(suffix);source.prefix.set(pref);
                var data=Data.styled("Birch",team,team,null,source.plateOptions(),26,16.6f,11.8,false);
                var row=Nameplate.layout(METRICS,data,82,1,500);
                assert data.parts.name().plain.equals("Birch");
                assert data.parts.before().substantive()==pref;
                assert data.parts.after().plain.contains("pts")== (suffix&&mode!=2);
                assert data.parts.after().plain.contains("tail")== (suffix&&mode!=2);
                var actual=run(row,Part.SUFFIX).ink().ordered();boolean[] ok={false};
                actual.accept((i,s,cp)->{if(cp==0xe011)ok[0]=s.getColor().getRgb()==rgb && s.getFont().equals(PACK);return true;});
                assert ok[0];assert row.runs().stream().anyMatch(r->r.part()==Part.PING)==(mode==0);
                assert row.runs().stream().anyMatch(r->r.part()==Part.DISTANCE)==(mode!=2);
                assert row.runs().stream().filter(r->r.part()==Part.DIVIDER).count()==(mode==0?2:1);
                assert text(row,Part.HEALTH).equals("16.6") && source.serverSuffix.visible()==(mode!=2);
                assert source.serverSuffix.get()==suffix && source.ping.get() && source.distance.get();
            }
        }
        // A custom font can map one alphabetic character to a microphone. Its style
        // run is a boundary even when there is no whitespace after the server rank.
        var canonical=Text.empty().append("VIP ").append("Birch").append(" GUILD");
        var newBadge=Text.literal("N").setStyle(Style.EMPTY.withFont(PACK).withColor(0x49dd78).withBold(true));
        var displayed=Text.empty().append("VIP ").append("Birch").append(Text.literal(" GUILD").append(newBadge));
        for(int mode=0;mode<3;mode++)for(boolean suffix:new boolean[]{false,true}){
            var p=Data.styled("Birch",displayed,canonical,null,new Nameplate.Options(mode,true,suffix,1),26,20f,12d,false).parts.after();
            assert p.plain.contains("N") && p.plain.contains("GUILD")==(mode!=2 && suffix):p.plain;
            int at=p.plain.indexOf("N");assert p.styleAt(at).getFont().equals(PACK) && rgb(p,at)==0x49dd78 && p.styleAt(at).isBold();
        }
        var touchTab=Text.literal("Rank Birch").append(newBadge.copy()).append(" 900");
        var touch=Data.styled("Birch",null,null,touchTab,new Nameplate.Options(2,true,false,1),26,20f,12d,false).parts;
        assert touch.before().plain.equals("Rank ") && touch.after().plain.equals("N") && rgb(touch.after(),0)==0x49dd78;
        var word=Text.literal("Rank Birch").append(Text.literal("N").setStyle(Style.EMPTY.withColor(0x49dd78))).append(" 900");
        assert Data.styled("Birch",null,null,word,new Nameplate.Options(0,true,false,1),null,null,null,false).parts.before().empty();
        var ambiguous=touchTab.copy().append(" Birch ").append(newBadge.copy());
        assert Data.styled("Birch",null,null,ambiguous,new Nameplate.Options(0,true,false,1),null,null,null,false).parts.before().empty();
        var stale=Text.empty().append("VIP ").append("Birch").append(Text.literal(" GUILD ").append(newBadge.copy().setStyle(newBadge.getStyle().withColor(0xff3333))));
        var tab=Text.empty().append("Birch ").append(newBadge.copy()).append(" 24");
        var refreshed=Data.styled("Birch",null,stale,tab,new Nameplate.Options(2,true,false,1),26,20f,12d,false).parts.after();
        assert refreshed.plain.strip().equals("N") && rgb(refreshed,refreshed.plain.indexOf("N"))==0x49dd78:refreshed.plain;
        var copy=new Nametags();
        for(Setting<?> setting:source.settings.all())copy.settings.get(setting.name).fromJson(setting.toJson());
        assert copy.nameplateMode.index()==2 && !copy.serverSuffix.visible() && copy.serverSuffix.get();
        copy.nameplateMode.set("Компакт");assert copy.serverSuffix.visible() && copy.serverSuffix.get();
        var meters=Nameplate.layout(METRICS,new Data("Birch",null,26,16.6f,11.8,false),82,1,500);
        assert text(meters,Part.PING).equals("26ms") && text(meters,Part.DISTANCE).equals("12m");
        var narrow=Nameplate.layout(METRICS,new Data("Birch",null,26,16.6f,11.8,false),82,1,87);
        assert text(narrow,Part.NAME).equals("Birch") && text(narrow,Part.HEALTH).equals("16.6");
        assert narrow.runs().stream().noneMatch(r->r.part()==Part.PING);
    }
    private static void styled() {
        int teamColor=0x9CCBFD, red=0xCF2F48, gold=0xCAB813;
        var rank=Text.empty().append(Text.literal("VI").setStyle(Style.EMPTY.withColor(red).withBold(true))).append("P ");
        var team=Text.empty().append(rank).append("Tulipeni").append(Text.literal(" [A]").setStyle(Style.EMPTY.withItalic(true))).setStyle(Style.EMPTY.withColor(teamColor));
        var nick=Text.empty().append(Text.literal("Tuli").setStyle(Style.EMPTY.withUnderline(true).withStrikethrough(true))).append(Text.literal("peni").setStyle(Style.EMPTY.withColor(gold)));
        for(int badgeRGB:new int[]{0x22C855,0xF13730,0xEBCD21}){
            var badge=Text.literal("\uE011").setStyle(Style.EMPTY.withFont(PACK).withColor(badgeRGB));
            var tab=Text.empty().append("VIP ").append(badge).append(" ").append(nick).append(" 35 HP");
            for(int theme:new int[]{0xffa455dd,0xff86f5ce,0xff126789}){
                Theme.setAccent(theme);
                Data data=Data.styled("Tulipeni",team,team,tab,true,31,20f,3.7,true);
                var p=data.parts;assert p.before().plain.equals("VIP \uE011 "):p.before().plain;
                assert p.name().plain.equals("Tulipeni") && p.after().plain.equals(" [A]") && p.after().styleAt(1).isItalic();
                assert rgb(p.before(),0)==red && p.before().styleAt(1).isBold() && rgb(p.before(),2)==teamColor;
                assert rgb(p.before(),4)==badgeRGB && p.before().styleAt(4).getFont().equals(PACK);
                assert p.name().styleAt(0).isUnderlined() && p.name().styleAt(0).isStrikethrough() && rgb(p.name(),0)==teamColor && rgb(p.name(),4)==gold;
                Layout nativeRow=Nameplate.layout(METRICS,data,82,1,400);assert nativeRow.height()>=22 && run(nativeRow,Part.NAME).color()==0xffffffff;
                var actual=run(nativeRow,Part.PREFIX).ink().ordered();boolean[] ok={false};actual.accept((i,s,c)->{if(c==0xe011)ok[0]=s.getColor().getRgb()==badgeRGB && s.getFont().equals(PACK);return true;});assert ok[0];
                Data off=Data.styled("Tulipeni",team,team,tab,false,null,null,null,true);
                assert off.parts.before().empty() && off.parts.after().empty() && rgb(off.parts.name(),4)==gold;
                assert !p.before().plain.contains("35") && !p.after().plain.contains("35");
            }
        }
        var absent=Data.styled("Tulipeni",null,null,Text.literal("ADMIN SomeTulipeniX"),true,null,null,null,false);
        assert absent.parts.before().empty() && absent.name().equals("Tulipeni");
        var custom=Text.literal("\uE010 \uE011").setStyle(Style.EMPTY.withFont(PACK).withColor(0x33DD33));
        var only=Text.empty().append(custom).append(" ").append("Tulipeni").append(" ★ 102ms");
        var live=Data.styled("Tulipeni",null,null,only,true,null,null,null,false);
        assert live.parts.before().plain.equals("\uE010 \uE011 ") && live.parts.before().styleAt(1).getFont().equals(PACK);
        assert live.parts.after().plain.equals(" ★");
        var plainTeam=Text.literal("VIP Tulipeni");
        var tintedTab=Text.empty().append(Text.literal("VIP ").setStyle(Style.EMPTY.withColor(red))).append("Tulipeni");
        var same=Data.styled("Tulipeni",plainTeam,plainTeam,tintedTab,true,null,null,null,false);
        assert rgb(same.parts.before(),0)==red;
        var mismatched=Text.empty().append(Text.literal("\uE011").setStyle(Style.EMPTY.withFont(PACK).withColor(gold))).append(" Tulipeni");
        var mixed=Data.styled("Tulipeni",plainTeam,plainTeam,mismatched,true,null,null,null,false);
        assert mixed.parts.before().plain.equals("VIP \uE011 ") && rgb(mixed.parts.before(),4)==gold;
        var freeTail=Text.empty().append("Tulipeni ").append(Text.literal("KILLS").setStyle(Style.EMPTY.withFont(PACK))).append(" 10");
        assert Data.styled("Tulipeni",null,null,freeTail,true,null,null,null,false).parts.after().empty();
        var withSuffix=Text.literal("[R] Birch [A]");
        var trailingBadge=Text.empty().append("[R] Birch [A] ").append(Text.literal("\uE011").setStyle(Style.EMPTY.withFont(PACK).withColor(red))).append(" 123");
        var tail=Data.styled("Birch",withSuffix,withSuffix,trailingBadge,true,null,null,null,false).parts.after();
        assert tail.plain.equals(" [A] \uE011") && rgb(tail,5)==red && tail.styleAt(5).getFont().equals(PACK);
        var tailAfterValue=Text.empty().append("[R] Birch [A] 123 ").append(Text.literal("\uE011").setStyle(Style.EMPTY.withFont(PACK)));
        assert Data.styled("Birch",withSuffix,withSuffix,tailAfterValue,true,null,null,null,false).parts.after().plain.equals(" [A]");
        var inherited=NameplateText.read(Text.empty().append(Text.literal("§cA§rB")).setStyle(Style.EMPTY.withColor(gold).withItalic(true)),Style.EMPTY);
        assert rgb(inherited,0)==0xff5555 && rgb(inherited,1)==gold && inherited.styleAt(1).isItalic();
        var hex=NameplateText.literal("§x§1§2§a§b§c§dZ");assert hex.plain.equals("Z") && rgb(hex,0)==0x12abcd;
        var tight=Text.empty().append("VIP").append("Tulipeni").append("XYZ").setStyle(Style.EMPTY.withColor(red));
        var compact=Data.styled("Tulipeni",tight,tight,null,true,null,null,null,false);
        assert compact.parts.before().plain.equals("VIP") && compact.parts.after().plain.equals("XYZ");
        assert NameplateText.literal("x".repeat(511)+"🌟").plain.length()==511;
        var ambiguous=Data.styled("Bob",null,null,Text.literal("[Bob] Bob 400"),true,null,null,null,false);
        assert ambiguous.parts.before().empty() && ambiguous.parts.after().empty();
    }
    private static void badgeTruncation() {
        var prefix=Text.literal("Very-long-synthetic-rank-XYZ ").setStyle(Style.EMPTY.withColor(0xe31777));
        var team=Text.empty().append(prefix).append("ProbeNick").append(" +");
        var icon=Text.literal("\uE521").setStyle(Style.EMPTY.withFont(PACK).withColor(0xE34954));
        var tab=Text.empty().append(prefix.copy()).append(icon).append(" ProbeNick + 999");
        var data=Data.styled("ProbeNick",team,team,tab,true,31,20f,3.7,false);
        for(int w:new int[]{160,180,200,230,260,292,400}) {
            var l=Nameplate.layout(METRICS,data,82,1,w);
            assert l.width()<=w;
            var run=run(l,Part.PREFIX);
            assert run.text().contains("\uE521"):run.text()+" @ "+w;
            assert run.text().contains("…") || !run.text().contains("Very-long-synthetic-rank-XYZ"):run.text();
            assert !run.text().contains("999");
            boolean[] valid={false};
            run.ink().ordered().accept((index,style,cp)->{if(cp==0xe521)valid[0]= style.getColor().getRgb()==0xe34954 && style.getFont().equals(PACK);return true;});
            assert valid[0];
        }
        // Two independent badges at opposite edges, including supplementary-plane
        // and a custom-font space. They may outlive rank truncation, not each other.
        var dual=Text.empty().append(Text.literal("\uD83C\uDF1F ").setStyle(Style.EMPTY.withColor(0x00ff03))).append(prefix.copy()).append(icon).append(" ProbeNick");
        var decorated=Data.styled("ProbeNick",null,null,dual,true,null,null,null,false);
        var tested=run(Nameplate.layout(METRICS,decorated,82,1,160),Part.PREFIX);
        assert tested.text().contains("\uD83C\uDF1F") && tested.text().contains("\uE521");
        assert tested.text().codePoints().noneMatch(c->c>=0xd800 && c<=0xdfff);
        var tail=Text.empty().append("ProbeNick ").append(Text.literal("very long known suffix ").setStyle(Style.EMPTY.withColor(0x00ff03)));
        var tailTab=Text.empty().append(tail.copy()).append(icon).append(" 999");
        var suffix=Data.styled("ProbeNick",tail,tail,tailTab,true,31,20f,3.7,false);
        var suffixRun=run(Nameplate.layout(METRICS,suffix,82,1,292),Part.SUFFIX);
        assert suffixRun.text().contains("\uE521") && !suffixRun.text().contains("999");
        // Custom negative/positive spaces remain part of the badge token, not separators.
        var complex=Text.empty().append(prefix.copy()).append(Text.literal("\uE010 \uE521").setStyle(Style.EMPTY.withFont(PACK))).append(" ProbeNick");
        var custom=Data.styled("ProbeNick",null,null,complex,true,null,null,null,false);
        assert run(Nameplate.layout(METRICS,custom,82,1,160),Part.PREFIX).text().contains("\uE010 \uE521");
        assert Nameplate.textY(12,17,0,9,1)==16;
        assert Nameplate.textY(12,17,-4,8,1)==19;
        assert Nameplate.textY(12,15,0,9,.75f)==16.125f;
    }
    private static int rgb(NameplateText.Rich r,int i){return r.styleAt(i).getColor().getRgb();}
    private static Nameplate.Run run(Layout row,Part part) {return row.runs().stream().filter(r->r.part()==part).findFirst().orElseThrow();}
    private static String text(Layout row,Part part){return run(row,part).text();}
    private static int matrix(){
        int n=0;for(int pct=25;pct<=150;pct+=5){float scale=pct/100f;
            for(int mask=0;mask<32;mask++){
                Data d=new Data((mask&16)==0?"Тест_игрок":"ШирокоеИмя".repeat(4),(mask&1)!=0?"Модератор⚒🌟".repeat(6):null,(mask&2)!=0?123:null,(mask&4)!=0?25.7f:null,(mask&8)!=0?101.25:null,false);
                for(int w:new int[]{1,11,23,33,52,69,97,112,145,165,211,320,632,960,980}){
                    var l=Nameplate.layout(METRICS,d,82,scale,w);assert l.width()<=w && l.width()>=0;
                    if(l.width()>0){int cursor=Math.round(4.5f*scale);boolean hasName=false,div=false;
                        for(var r:l.runs()){assert r.width()>0 && r.x()>=cursor && r.x()+r.width()<=w-Math.round(4.5f*scale);assert r.text().codePoints().noneMatch(c->c>=0xd800 && c<=0xdfff);
                            assert !(div && r.part()==Part.DIVIDER);div=r.part()==Part.DIVIDER;hasName|=r.part()==Part.NAME;cursor=r.x()+r.width();}
                        assert hasName && !div && cursor+Math.round(4.5f*scale)==l.width();
                    }else assert l.height()==0 && l.runs().isEmpty();n++;
                }
            }
        }return n;
    }
}
