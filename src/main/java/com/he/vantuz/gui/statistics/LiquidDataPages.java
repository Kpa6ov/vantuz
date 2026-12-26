package com.he.vantuz.gui.statistics;

import com.he.vantuz.gallery.GalleryLibrary;
import com.he.vantuz.gallery.GalleryRuntime;
import com.he.vantuz.gallery.GalleryTextures;
import com.he.vantuz.gui.Theme;
import com.he.vantuz.gui.UiFont;
import com.he.vantuz.gui.gallery.GalleryViewer;
import com.he.vantuz.gui.gallery.GalleryScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

import static com.he.vantuz.gui.statistics.LiquidDataLayout.*;
import static com.he.vantuz.gui.UiFont.*;

/** Embedded body below the shared Liquid window header; no owned framebuffer or data store. */
public final class LiquidDataPages {
    private static final String[] LABELS={"Боёв","Побед","Поражений","Без итога","Убийств","Смертей"};
    private static final String[] RANGES={"Всё время","7 дней","30 дней"};
    private static final int PANEL=0x350c1827, EDGE=0x23f4fbff;
    private record Hit(Rect rect,Runnable action) {}
    private final List<Hit> hits=new ArrayList<>(8);
    private final CenterShellSelection selection=new CenterShellSelection();
    private CenterData.View measured;
    private final String[] values=new String[6];
    private double fraction;
    private String percentage;
    private StatisticsCenterScreen center;
    private final Runnable discardAdvanced=()->center=null;
    private GalleryScreen fullGallery;
    private java.util.UUID focusImage;
    private GalleryTextures thumbs;
    private GalleryLibrary library;
    private DrawContext ctx;
    private TextRenderer font;
    private Screen host;
    private float scale;
    private int wx,wy,mouseX,mouseY;

    public void draw(boolean gallery,DrawContext c,TextRenderer tr,int wx,int wy,float scale,
                     int mx,int my,Screen parent,Runnable back) {
        this.wx=wx;this.wy=wy;this.scale=scale;this.mouseX=mx;this.mouseY=my;this.host=parent;
        this.ctx=c;this.font=tr;hits.clear();
        try {
            Rect body=r(0,70,980,530);
            c.enableScissor(body.x(),body.y(),body.x()+body.w(),body.y()+body.h());
            try {
                button(30,94,32,32,CROSS_ICON,"\ue5c4",back);
                text(CROSS_TITLE,gallery?"Галерея":"Статистика",72,94,32,400,Theme.TEXT);
                if(gallery) gallery();
                else {releaseGallery(); statistics();}
            } finally { c.disableScissor(); }
        } finally { this.ctx=null;this.font=null; }
    }

    private void statistics() {
        refreshScope(selection,CenterData.source(),Clock.systemDefaultZone(),discardAdvanced);
        var v=selection.view();
        if(measured!=v) {
            measured=v;
            for(int i=0;i<values.length;i++){long n=count(v.totals(),i);values[i]=n<0?"—":Long.toString(n);}
            fraction=winShare(count(v.totals(),1),count(v.totals(),2));
            percentage=percent(fraction);
        }
        button(749,94,201,32,CENTER_12,"Центр статистики  ›",()->{
            if(center==null)center=new StatisticsCenterScreen(host,null,selection);
            MinecraftClient.getInstance().setScreen(center);
        });
        text(CROSS_ICON,"\ue7fd",30,144,36,22,Theme.TEXT);
        String scope=CenterShellSelection.scope(v.snapshot());
        if(!v.snapshot().available())scope="Статистика недоступна";
        else if(v.partial()&&!v.snapshot().incomplete())scope+=" · неполные данные";
        if(!v.server().isEmpty())scope+=" · "+v.server();
        text(CENTER_13,scope,58,144,36,622,Theme.TEXT);
        panel(734,144,216,37,13,0x3b081123);
        int[] left={738,821,881,946};
        for(int i=0;i<3;i++) {
            int p=PERIODS[i],x=left[i],w=left[i+1]-x-(i<2?3:0);
            Rect clip=r(x,148,w,29);
            if(selection.period()==p)fill(clip,10,(Theme.ACCENT&0xffffff)|0x40000000);
            else if(clip.contains(mouseX,mouseY))fill(clip,10,0x19ffffff);
            centered(CENTER_12,RANGES[i],clip,Theme.TEXT);
            hits.add(new Hit(clip,()->choosePeriod(selection,p,discardAdvanced)));
        }
        for(int i=0;i<6;i++) {
            int x=gridX(i), y=199+105*(i/3);
            panel(x,y,296,89,17,PANEL);
            text(CENTER_12,LABELS[i],x+17,y+14,21,260,com.he.vantuz.gui.LiquidControls.DIM);
            text(CROSS_TITLE,values[i],x+17,y+42,30,260,i==1?Theme.ACCENT:i==2?0xffffb3bb:Theme.TEXT);
        }
        panel(30,411,920,74,17,PANEL);
        text(CENTER_13,"Победы среди боёв с известным исходом",47,426,23,685,Theme.TEXT);
        Rect pc=r(735,426,198,23);
        CENTER_13_BOLD.drawRightBaseline(ctx,font,percentage,pc.x()+pc.w(),CENTER_13_BOLD.baselineInBox(pc.y(),pc.h()),Theme.TEXT);
        Rect bar=r(47,461,886,6);
        fill(bar,6,0x25ffffff);
        if(Double.isFinite(fraction)&&fraction>0)
            fill(new Rect(bar.x(),bar.y(),Math.max(1,(int)Math.round(bar.w()*fraction)),bar.h()),6,Theme.ACCENT);
    }

    // The full screen normally consumes Change.ACCOUNT and resets its route. If this
    // body saw the change first, its cached detail/search must be invalidated here.
    static void refreshScope(CenterShellSelection filters,CenterData.Source source,Clock clock,Runnable discard) {
        if(filters.refresh(source,clock)==CenterShellSelection.Change.ACCOUNT)discard.run();
    }
    static void choosePeriod(CenterShellSelection filters,int value,Runnable discard) {
        if(filters.period()!=value){filters.period(value);discard.run();}
    }

    private void gallery() {
        if(library==null){library=GalleryRuntime.library();thumbs=new GalleryTextures(library);library.refresh();}
        library.poll();
        GalleryLibrary.Snapshot snap=library.snapshot();
        button(749,94,201,32,CENTER_12,"Вся галерея · "+snap.entries().size()+"  ›",()->{
            if(fullGallery==null)fullGallery=new GalleryScreen(host,library,focusImage);
            MinecraftClient.getInstance().setScreen(fullGallery);
        });
        List<GalleryLibrary.Entry> entries=snap.entries();
        thumbs.beginFrame();
        try {
            if(entries.isEmpty()) {
                panel(30,144,920,173,17,PANEL);
                String title=snap.loading()?"Загружаем галерею…":!snap.error().isBlank()?"Галерея недоступна":"Здесь появятся скриншоты";
                text(CENTER_18,title,54,177,36,850,Theme.TEXT);
                String detail=snap.loading()?"Проверяем локальные снимки.":!snap.error().isBlank()?snap.error():"Сделайте снимок в игре или откройте всю галерею для импорта.";
                text(CENTER_13,detail,54,220,36,850,com.he.vantuz.gui.LiquidControls.DIM);
            }
            for(int i=0;i<Math.min(entries.size(),3);i++) {
                int x=gridX(i),y=144;
                var entry=entries.get(i);Rect tile=r(x,y,296,173);
                var frame=thumbs.thumbnail(entry);
                if(frame==null || frame.width()<=0 || frame.height()<=0) {
                    panel(x,y,296,173,17,PANEL);
                    text(CENTER_12,thumbs.failedThumbnail(entry)?"Миниатюра недоступна":"Загружаем миниатюру…",x+17,y+43,28,257,com.he.vantuz.gui.LiquidControls.DIM);
                } else {
                    roundedPhoto(tile,frame);
                    Theme.hairline(ctx,tile.x(),tile.y(),tile.w(),tile.h(),rad(17),1,EDGE);
                }
                Rect fade=r(x,y+105,296,68);
                Theme.gradient(ctx,fade.x(),fade.y(),fade.w(),fade.h(),rad(17),0xff000000,0,162,false);
                Rect caption=r(x+17,y+129,232,31);
                String name=CENTER_13_BOLD.trim(font,entry.name(),caption.w());
                CENTER_13_BOLD.drawBaseline(ctx,font,name,caption.x(),
                        CENTER_13_BOLD.baselineInBox(caption.y(),caption.h()),0xfff5f8ff);
                CROSS_ICON.drawBaseline(ctx,font,"\ue56b",caption.x()+CENTER_13_BOLD.width(font,name)+rad(8),
                        CROSS_ICON.baselineInBox(caption.y(),caption.h()),0xfff5f8ff);
                if(tile.contains(mouseX,mouseY)||entry.id().equals(focusImage))
                    Theme.hairline(ctx,tile.x(),tile.y(),tile.w(),tile.h(),rad(17),1,Theme.ACCENT);
                hits.add(new Hit(tile,()->openImage(entries,entry)));
            }
        } finally {thumbs.endFrame();}
    }
    private void openImage(List<GalleryLibrary.Entry> entries,GalleryLibrary.Entry entry) {
        if(library==null || !library.current(entry)){if(library!=null)library.refresh();return;}
        var mc=MinecraftClient.getInstance();
        Screen parent=host;
        mc.setScreen(new GalleryViewer(library,GalleryRuntime.actions(),entries,entry.id(),id->{focusImage=id;mc.setScreen(parent);}));
    }
    /** Coalesce equal scanline widths: a real image clipped to the rounded silhouette, never painted-over corners. */
    private void roundedPhoto(Rect tile,GalleryTextures.Frame frame) {
        int[] uv=crop(frame.width(),frame.height(),tile.w(),tile.h());
        int radius=Math.min(rad(17),Math.min(tile.h(),tile.w())/2);
        blitBand(tile,frame,uv,0,radius,tile.h()-2*radius);
        for(int row=0;row<radius;) {
            int inset=inset(radius,row),end=row+1;
            while(end<radius&&inset(radius,end)==inset)end++;
            blitBand(tile,frame,uv,inset,row,end-row);
            blitBand(tile,frame,uv,inset,tile.h()-end,end-row);
            row=end;
        }
    }
    private static int inset(int r,int y) {double d=r-y-.5;return (int)Math.round(r-Math.sqrt(Math.max(0,r*r-d*d)));}
    private void blitBand(Rect t,GalleryTextures.Frame f,int[] uv,int inset,int y,int h) {
        if(h<=0||t.w()<=inset*2)return;
        ctx.enableScissor(t.x()+inset,t.y()+y,t.x()+t.w()-inset,t.y()+y+h);
        try { ctx.drawTexture(RenderPipelines.GUI_TEXTURED,f.texture(),t.x(),t.y(),uv[0],uv[1],t.w(),t.h(),uv[2],uv[3],f.width(),f.height()); }
        finally { ctx.disableScissor(); }
    }

    public boolean click(double x,double y,int button) {
        if(button!=0||host==null||MinecraftClient.getInstance().currentScreen!=host)return false;
        for(var hit:hits)if(hit.rect().contains(x,y)){
            Runnable action=hit.action();hits.clear();action.run();return true;
        }
        return false;
    }
    /** Host calls on tab change/removal. Filters survive opening and closing advanced screens. */
    public void leave(){hits.clear();host=null;releaseGallery();}
    private void releaseGallery(){if(thumbs!=null){thumbs.close();thumbs=null;}library=null;}
    private Rect r(int x,int y,int w,int h){return rect(wx,wy,scale,x,y,w,h);}
    private int rad(int v){return Math.max(1,Math.round(v*scale));}
    private void fill(Rect p,int radius,int color){if(p.w()>0&&p.h()>0)Theme.rounded(ctx,p.x(),p.y(),p.w(),p.h(),rad(radius),color);}
    private void panel(int x,int y,int w,int h,int radius,int color){
        Rect a=r(x,y,w,h);fill(a,radius,color);Theme.hairline(ctx,a.x(),a.y(),a.w(),a.h(),rad(radius),1,EDGE);
    }
    private void text(UiFont face,String value,int x,int y,int h,int w,int color){
        Rect a=r(x,y,w,h);face.drawBaseline(ctx,font,face.trim(font,value,a.w()),a.x(),face.baselineInBox(a.y(),a.h()),color);
    }
    private void centered(UiFont face,String value,Rect a,int color){
        face.drawCenteredY(ctx,font,face.trim(font,value,a.w()),a.x()+a.w()/2,a.y()+a.h()/2,color);
    }
    private void button(int x,int y,int w,int h,UiFont face,String label,Runnable action){
        Rect a=r(x,y,w,h);boolean hot=a.contains(mouseX,mouseY);
        if(hot||w>40)panel(x,y,w,h,10,hot?0x2dffffff:0x240c1827);
        centered(face,label,a,hot?Theme.TEXT:com.he.vantuz.gui.LiquidControls.DIM);hits.add(new Hit(a,action));
    }
}
