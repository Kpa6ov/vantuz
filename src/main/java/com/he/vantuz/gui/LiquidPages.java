package com.he.vantuz.gui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.entity.player.SkinTextures;

import java.util.List;
import java.util.function.Consumer;
import static com.he.vantuz.gui.LiquidPageLayout.*;

/** Native content inside the shell's one outer surface; pages own no permanent textures or input. */
final class LiquidPages {
    enum Destination { MODULES, ACCOUNTS, GALLERY, APPEARANCE }
    @FunctionalInterface interface Hits { void add(int x,int y,int w,int h,Runnable action); }
    record Action(String label, boolean primary, boolean enabled, Runnable run) {}
    record Account(String name, String status, String address, int color, SkinTextures skin,
                   boolean active, List<Action> actions) {}
    private static final String[] HOME = {"Открыть клиент","Аккаунты","Галерея","Оформление"};
    private static final String[] MATERIALS = {"Liquid","Frost","Graphite"};
    private static final String[] MATERIAL_HINTS = {
        "Прозрачное стекло с бликами","Мягкое рассеивание фона","Плотные тёмные панели"};
    private static final String[] MATERIAL_ICONS = {"\uE798","\uEB3B","\uE8F0"};
    private static final LiquidAppearance.Material[] MODES = {LiquidAppearance.Material.LIQUID,
            LiquidAppearance.Material.FROST, LiquidAppearance.Material.GRAPHITE};
    final LiquidPageLayout layout;
    final DrawContext c;
    final TextRenderer tr;
    final GuiMetrics m;
    final int mx, my, clipTop, clipBottom;
    final Hits hits;

    LiquidPages(DrawContext c, TextRenderer tr, GuiMetrics m, int wx, int wy, int mx, int my,
                int clipTop, int clipBottom, Hits hits) {
        this.c=c; this.tr=tr; this.m=m; this.mx=mx; this.my=my; this.clipTop=clipTop;
        this.clipBottom=clipBottom; this.hits=hits; this.layout=new LiquidPageLayout(wx,wy,m.u);
    }
    void title(String name, String note, Runnable back) {
        Box b=layout.box(29,93,33,33);
        boolean over=b.contains(mx,my);
        if(over) Theme.pill(c,b.x(),b.y(),b.w(),b.h(),0x18ffffff);
        UiFont.CROSS_ICON.drawCenteredY(c,tr,"\uE5C4",b.x()+b.w()/2,b.y()+b.h()/2,LiquidControls.DIM);
        register(b,back);
        text(UiFont.CROSS_TITLE,name,layout.box(72,92,405,36),Theme.TEXT);
        Box nb=layout.box(490,92,460,36);
        UiFont.CENTER_12.drawRightBaseline(c,tr,UiFont.CENTER_12.trim(tr,note,nb.w()),nb.right(),
                UiFont.CENTER_12.baselineInBox(nb.y(),nb.h()),LiquidControls.DIM);
    }
    void home(Consumer<Destination> navigate) {
        Box title=layout.box(330,171,320,85);
        var wordmark=UiFont.LIQUID_WORDMARK; int tracking=-m.dp(3);
        int wordW=wordmark.trackedWidth(tr,"Vantuz",tracking);
        wordmark.drawBaselineTracked(c,tr,"Vantuz",title.x()+(title.w()-wordW)/2,
                wordmark.baselineInBox(title.y(),title.h()),Theme.TEXT,tracking);
        plate(layout.box(330,256,320,210),17);
        for(int i=0;i<HOME.length;i++) {
            Destination dst=Destination.values()[i];
            button(layout.homeButton(i), HOME[i], i==0, false, true, ()->navigate.accept(dst));
        }
    }
    void accounts(List<Account> accounts) {
        if(accounts.isEmpty()) {
            Box b=layout.box(30,144,920,98); plate(b,17);
            text(UiFont.CENTER_16,"Список аккаунтов пуст",layout.box(49,159,874,28),Theme.TEXT);
            text(UiFont.CENTER_12,"Добавьте ник через «Управление аккаунтами» или Правый Ctrl.",
                    layout.box(49,194,874,24),LiquidControls.DIM);
        }
        for(int i=0;i<accounts.size();i++) {
            Account a=accounts.get(i);
            int x=gridLeft(i), y=gridTop(i,ACCOUNT_H);
            Box outer=layout.box(x,y,CARD_W,ACCOUNT_H);
            if(outer.bottom()<=clipTop || outer.y()>=clipBottom) continue;
            plate(outer,16);
            // Real world remains visible through the top band; no fetched or simulated world artwork.
            Box band=layout.box(x+1,y+1,CARD_W-2,56);
            Theme.gradient(c,band.x(),band.y(),band.w(),band.h(),m.radius(15),Theme.ACCENT,48,3,true);
            Box head=layout.box(x+13,y+52,38,38);
            Theme.rounded(c,head.x(),head.y(),head.w(),head.h(),m.radius(9),Theme.alpha(Theme.HEADER,225));
            if(a.skin()!=null) {
                Box face=layout.box(x+16,y+55,32,32);
                PlayerSkinDrawer.draw(c,a.skin(),face.x(),face.y(),face.w(),0xffffffff);
            } else {
                String initial = a.name().isBlank() ? "?" : a.name().substring(0,a.name().offsetByCodePoints(0,1));
                UiFont.CENTER_18.drawCenteredY(c,tr,initial,head.x()+head.w()/2,head.y()+head.h()/2,LiquidControls.DIM);
            }
            Box sb=layout.box(x+61,y+58,CARD_W-78,20);
            UiFont.CENTER_12.drawRightBaseline(c,tr,a.status(),sb.right(),
                    UiFont.CENTER_12.baselineInBox(sb.y(),sb.h()),a.color());
            text(UiFont.CENTER_18,a.name(),layout.box(x+16,y+101,CARD_W-32,26),Theme.TEXT);
            text(UiFont.CENTER_12,a.address(),layout.box(x+16,y+127,CARD_W-32,19),LiquidControls.DIM);
            int n=a.actions().size();
            for(int j=0;j<n;j++){
                Action ac=a.actions().get(j); double width=(CARD_W-32.0-8*(n-1))/n;
                Box ab=layout.box(x+16+j*(width+8),y+150,width,34);
                button(ab,ac.label(),false,a.active()||ac.primary(),ac.enabled(),ac.run());
            }
        }
    }
    void manage(Runnable manage) { button(layout.box(364,549,252,31),"Управление аккаунтами",false,false,true,manage); }
    static int styleEnd(int saved) {
        return saved<=0?400:406 + ((saved+2)/3)*42;
    }
    void styles(java.util.function.BooleanSupplier saveConfig,Consumer<String> toast) {
        var current=LiquidAppearance.snapshot();
        for(int i=0;i<MODES.length;i++){
            int left=gridLeft(i), top=CARD_Y;
            Box outer=layout.box(left,top,CARD_W,STYLE_H);
            if(outer.bottom()<=clipTop || outer.y()>=clipBottom) continue;
            plate(outer,17);
            Box tile=layout.box(left+17,top+17,34,34);
            Theme.rounded(c,tile.x(),tile.y(),tile.w(),tile.h(),m.radius(10),0x0de2edff);
            UiFont.CROSS_ICON.drawCenteredY(c,tr,MATERIAL_ICONS[i],tile.x()+tile.w()/2,tile.y()+tile.h()/2,Theme.ACCENT);
            text(UiFont.CENTER_20,MATERIALS[i],layout.box(left+17,top+65,CARD_W-34,28),Theme.TEXT);
            text(UiFont.CENTER_12,MATERIAL_HINTS[i],layout.box(left+17,top+105,CARD_W-34,20),LiquidControls.DIM);
            var mode=MODES[i]; boolean selected=mode==current.material();
            button(layout.box(left+17,top+140,CARD_W-34,30),selected?"Выбрано":"Применить",false,selected,true,()->{
                LiquidAppearance.set(LiquidAppearance.preset(mode)); Theme.apply(); if(!saveConfig.getAsBoolean()) toast.accept("Применено до выхода: не удалось записать оформление");
            });
        }
        button(layout.box(30,349,170,30),"+ Сохранить оформление",false,false,true,()->{
            if(LiquidAppearance.remember(Theme.ACCENT)) { toast.accept(saveConfig.getAsBoolean() ? "Оформление сохранено" : "Стиль находится в памяти: запись не удалась"); }
            else toast.accept("Все слоты оформления заняты");
        });
        int count=LiquidAppearance.savedCount();
        for(int i=0;i<count;i++){
            int slot=i; Box b=layout.box(gridLeft(i),397+(i/3)*42,CARD_W,30);
            if(b.bottom()<=clipTop || b.y()>=clipBottom)continue;
            button(b,"Мой стиль "+(i+1),false,false,true,()->{
                Integer color=LiquidAppearance.restore(slot);
                if(color!=null) { Theme.setAccent(color); toast.accept(saveConfig.getAsBoolean() ? "Оформление применено" : "Применено до выхода: запись не удалась"); }
            });
            Theme.circle(c,b.x()+m.dp(17),b.y()+b.h()/2f,m.dp(4),LiquidAppearance.savedAccent(i));
        }
    }
    void plate(Box b,int rad) {
        Theme.rounded(c,b.x(),b.y(),b.w(),b.h(),m.radius(rad),0x430c1827);
        Theme.gradient(c,b.x(),b.y(),b.w(),b.h(),m.radius(rad),0xffdceaff,10,0,true);
        Theme.border(c,b.x(),b.y(),b.w(),b.h(),m.radius(rad),0x26f4fbff);
    }
    private void text(UiFont font,String val,Box b,int color) {
        font.drawBaseline(c,tr,font.trim(tr,val,b.w()),b.x(),font.baselineInBox(b.y(),b.h()),color);
    }
    private void button(Box b,String label,boolean primary,boolean selected,boolean enabled,Runnable run) {
        boolean over=enabled && b.contains(mx,my) && my>=clipTop && my<clipBottom;
        int fill=primary?(over?Theme.mix(Theme.ACCENT,0xffffffff,.18f):Theme.ACCENT)
                :selected?Theme.alpha(Theme.ACCENT,40):over?0x24f4faff:0x0ff4faff;
        int ink=primary?contrast(fill):selected?Theme.ACCENT:enabled?Theme.TEXT:LiquidControls.DIM;
        int r=Math.min(b.h()/2,m.radius(12));
        Theme.rounded(c,b.x(),b.y(),b.w(),b.h(),r,fill);
        Theme.border(c,b.x(),b.y(),b.w(),b.h(),r,selected?Theme.alpha(Theme.ACCENT,110):0x27ffffff);
        UiFont.CENTER_12.drawCenteredY(c,tr,UiFont.CENTER_12.trim(tr,label,Math.max(0,b.w()-m.dp(12))),
                b.x()+b.w()/2,b.y()+b.h()/2,ink);
        if(enabled && run!=null)register(b,run);
    }
    static int contrast(int rgb){
        double r=channel((rgb>>>16)&255),g=channel((rgb>>>8)&255),b=channel(rgb&255);
        return .2126*r+.7152*g+.0722*b>.179?0xff0a1220:0xffffffff;
    }
    private static double channel(int value) {
        double n=value/255d;
        return n<=.04045?n/12.92:Math.pow((n+.055)/1.055,2.4);
    }
    private void register(Box b,Runnable run) {
        Box clipped=b.clip(clipTop,clipBottom);
        if(run!=null && clipped.w()>0 && clipped.h()>0)hits.add(clipped.x(),clipped.y(),clipped.w(),clipped.h(),run);
    }
}