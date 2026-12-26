// Java 21 | Minecraft 1.21.11 | Fabric
package com.he.vantuz.gui;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.Module;
import com.he.vantuz.module.ModuleManager;
import com.he.vantuz.module.render.HudWidget;
import com.he.vantuz.module.render.MediaPlayer;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.NumberSetting;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import java.util.*;
import static com.he.vantuz.gui.HudPanel.ROW;
import static org.lwjgl.glfw.GLFW.*;

/** Native projected HUD board. The clean preview and storage retain real scaled-screen coordinates. */
public class HudEditScreen extends VantuzGlassScreen {
    private static final int INSPECT_TOP = 48, FOOTER = 47;
    private final HudEditorChrome desktop = new HudEditorChrome();
    private final HudBoardLayout.View view = new HudBoardLayout.View();
    private boolean collapsed, windowed, lensOpen=true, layoutMenu, navMenu;
    private double gripX,gripY, panX,panY;
    private int chromeDrag, panButton=-1;
    private final List<Control> chrome = new ArrayList<>();
    private boolean focused;
    private record Control(String id,int x,int y,int w,int h,String hint,Runnable action) {
        boolean hit(double px,double py) {return px>=x && py>=y && px<x+w && py<y+h;}
    }
    private final HudPanel.Escape escape = new HudPanel.Escape();
    private final Anim gripHover = new Anim(0f,120f);

    private int canvasButton = -1;
    private final Screen parent;
    private final List<Module> elements;
    private final HudHistory history;
    private final List<Button> buttons = new ArrayList<>();
    private boolean typing, inspecting, additive, dragging;
    private int scroll, maxScroll, mx, my;
    private String widgetHelp="";
    private Module restoreStatisticsOwner;
    private com.he.vantuz.setting.ColorSetting fightColorEdit;
    private com.he.vantuz.setting.KeybindSetting widgetKeyCapture;
    private int inspectScroll, inspectMax, fixedContentHeight, clipTop, clipBottom = Integer.MAX_VALUE;
    private Module inspectOwner;
    private int inspectCount;
    private static final String[] ANCHOR_ROWS = {"Верхняя", "Средняя", "Нижняя"};
    private static final String[] ANCHOR_COLS = {"слева", "по центру", "справа"};
    private String query = "", notice = "";
    private long noticeUntil;
    private final Set<Integer> held = new HashSet<>();
    private record Button(int x, int y, int w, int clipTop, int clipBottom, String label,Runnable action) {
        boolean hit(double px, double py) {
            return px >= x && px < x+w && py >= Math.max(y,clipTop) && py < Math.min(y+ROW-1,clipBottom);
        }
    }

    public HudEditScreen(Screen parent) {
        super(Text.literal("HUD"));
        this.parent = parent;

        elements = VantuzClient.MODULES.all().stream().filter(ModuleManager::isHudElement).toList();
        history = new HudHistory(elements);
        HudEditor.setOpen(true);
        var stats=VantuzClient.MODULES.get(com.he.vantuz.module.render.StatisticsHud.class);
        if(stats!=null) HudEditor.selected.add(stats);
    }

    @Override protected void init() {
        // Screen.resize calls init too. setOpen resets selection and clean preview.
        finishGesture();
        buttons.clear();
        chrome.clear();
        focused=client.isWindowFocused();
        if (!HudEditor.isOpen()) {
            HudEditor.setOpen(true);
            if (restoreStatisticsOwner!=null) {
                history.saveIfChanged();
                HudEditor.selected.add(restoreStatisticsOwner);
                restoreStatisticsOwner=null;
                inspecting=true;
            }
            // Nametags returns here on key-down. Don't treat its held Esc as another exit.
            if (InputUtil.isKeyPressed(client.getWindow(),GLFW_KEY_ESCAPE)) escape.blockUntilRelease();
        }
    }

    private void button(DrawContext c, int x, int y, int w, String label, boolean on, Runnable action) {
        if (y + ROW - 1 <= clipTop || y >= clipBottom) return;
        Button b = new Button(x,y,w,clipTop,clipBottom,label,action);
        buttons.add(b);
        boolean over = b.hit(mx,my);
        Theme.rounded(c,x,y,w,ROW-1,Math.min(4,Theme.RADIUS),on ? Theme.alpha(Theme.ACCENT, over ? 65 : 38)
                : over ? Theme.HEADER : Theme.SURFACE);
        UiFont.SMALL_BOLD.drawCenteredY(c,textRenderer,UiFont.SMALL_BOLD.trim(textRenderer,label,w-4),
                x+w/2,y+(ROW-1)/2,on ? Theme.ACCENT : over ? Theme.TEXT : Theme.TEXT_DIM);
    }

    private void pair(DrawContext c, int y, String left, Runnable first, String right, Runnable second) {
        button(c,8,y,67,left,false,first);
        button(c,77,y,67,right,false,second);
    }

    private void title(DrawContext c, int y, String text) {
        UiFont.SMALL_BOLD.drawBaseline(c,textRenderer,UiFont.SMALL_BOLD.trim(textRenderer,text,134),
                9,UiFont.SMALL_BOLD.baselineInBox(y,ROW),Theme.TEXT);
    }

    private void number(DrawContext c,int y,String label,int value,int step,java.util.function.IntConsumer set) {
        button(c,8,y,20,"−",false,() -> history.edit(() -> set.accept(value-step)));
        button(c,124,y,20,"+",false,() -> history.edit(() -> set.accept(value+step)));
        UiFont.SMALL.drawCenteredY(c,textRenderer,UiFont.SMALL.trim(textRenderer,label+"  "+value,92),
                76,y+(ROW-1)/2,Theme.TEXT);
    }

    private Module selectedModule() {
        return HudEditor.selected.size()==1 ? HudEditor.selected.iterator().next() : null;
    }
    private static String display(Module m) {
        if(m instanceof com.he.vantuz.module.render.StatisticsHud)return "Статистика";
        if(m instanceof com.he.vantuz.module.extras.Nametags)return "NameTags";
        return m==null?"":switch(m.name) {case "FpsWidget"->"FPS";case "TpsWidget"->"TPS";default->m.name.replace("Widget","");};
    }
    private HudBoardLayout board() {
        int w=windowed?Math.max(1,(int)Math.round(width*.54)):width;
        int h=windowed?Math.max(1,(int)Math.round(height*.54)):height;
        return view.layout((width-w)/2,(height-h)/2,w,h,width,height);
    }
    private HudEditorChrome.Layout chromeShape() {
        Module m=selectedModule();
        HudBox b=m==null?null:HudBox.of(m);
        return desktop.layout(width,height,client.getWindow().getScaleFactor(),collapsed,lensOpen&&m!=null,
            b==null?174:b.w(),b==null?25:b.h());
    }
    private static HudPanel.Frame localPanel(HudEditorChrome.Layout ui) {
        return new HudPanel.Frame(0,0,Math.round(ui.left().w()/ui.unit()),ui.logicalH(),ui.folded());
    }
    private void focusSelection() {
        var b=board();var ui=chromeShape();var m=selectedModule();
        HudBox box=m==null?null:HudBox.of(m);
        if(box==null){
            notifyUser("Имя привязано к игроку · используйте крупный вид");
            lensOpen=true;return;
        }
        var bounds=new HudEditorChrome.Rect(b.x(),b.y(),b.w(),b.h());
        var free=HudEditorChrome.free(bounds,List.of(ui.left(),ui.lens(),ui.bar()),(double)box.w()/Math.max(1,box.h()),4);
        if(free.w()<12 || free.h()<12){
            collapsed=true;ui=chromeShape();
            free=HudEditorChrome.free(bounds,List.of(ui.left(),ui.lens(),ui.bar()),(double)box.w()/Math.max(1,box.h()),2);
        }
        view.focus(b,box.x(),box.y(),box.w(),box.h(),free.x(),free.y(),free.w(),free.h());
    }
    private void notifyUser(String message) {notice=message;noticeUntil=System.currentTimeMillis()+2200;}

    @Override public void render(DrawContext c,int mouseX,int mouseY,float delta) {
        if(focused && !client.isWindowFocused()){
            finishGesture();held.clear();typing=false;widgetKeyCapture=null;escape.release();
        }
        focused=client.isWindowFocused();
        var board=board();var ui=chromeShape();var left=ui.left();
        widgetHelp="";buttons.clear();chrome.clear();UiFont.setScale(1f);
        mx=(int)Math.floor((mouseX-left.x())/ui.unit());my=(int)Math.floor((mouseY-left.y())/ui.unit());
        if(HudEditor.previewOnly) {
            HudMagnifier.watch(null);
            HudEditor.render(c,mouseX,mouseY,GuiMetrics.of(1f));
            return;
        }
        HudMagnifier.watch(lensOpen?selectedModule():null);
        boolean covered=ui.left().has(mouseX,mouseY)||ui.lens().has(mouseX,mouseY)||ui.bar().has(mouseX,mouseY)||chromeDrag!=0;
        double hx=board.inside(mouseX,mouseY)&&!covered?board.realX(mouseX):-9999;
        double hy=board.inside(mouseX,mouseY)&&!covered?board.realY(mouseY):-9999;
        HudWorldBackdrop.draw(c,board);
        c.enableScissor(board.x(),board.y(),board.x()+board.w(),board.y()+board.h());
        var pose=c.getMatrices();pose.pushMatrix();
        try {
            pose.translate((float)board.ox(),(float)board.oy());
            pose.scale((float)board.scale(),(float)board.scale());
            HudEditor.renderGrid(c,board.scale());HudEditor.render(c,hx,hy,GuiMetrics.of(1f));HudEditor.renderGuides(c);
        } finally {pose.popMatrix();c.disableScissor();}
        if(windowed)Theme.border(c,board.x(),board.y(),board.w(),board.h(),1,Theme.alpha(Theme.ACCENT,135));
        drawLens(c,ui,mouseX,mouseY);
        pose.pushMatrix();
        try {
            pose.translate((float)left.x(),(float)left.y());pose.scale(ui.unit(),ui.unit());
            drawPanel(c,localPanel(ui),my>=0&&my<24&&mx>=0&&mx<119);
        } finally {pose.popMatrix();}
        var fold=new HudEditorChrome.Rect(left.right()-Math.round(30*ui.unit()),left.y(),
            Math.round(30*ui.unit()),Math.round(24*ui.unit()));
        chrome.add(new Control("fold",fold.x(),fold.y(),fold.w(),fold.h(),"Свернуть или раскрыть панель · H",this::togglePanel));
        drawToolbar(c,ui,board,mouseX,mouseY);
        String hint=System.currentTimeMillis()<noticeUntil?notice:widgetHelp;
        for(var control:chrome)if(control.hit(mouseX,mouseY)){hint=control.hint;break;}
        if(!hint.isBlank())drawHint(c,ui,hint,mouseX,mouseY);
    }
    private void chip(DrawContext c,String id,HudEditorChrome.Rect r,String label,String hint,
                      boolean on,int mx,int my,Runnable action) {
        var f=new Control(id,r.x(),r.y(),r.w(),r.h(),hint,action);chrome.add(f);
        int radius=Math.max(2,r.h()/3);
        if(on||f.hit(mx,my))Theme.rounded(c,r.x(),r.y(),r.w(),r.h(),radius,on?Theme.alpha(Theme.ACCENT,66):0x29FFFFFF);
        if(on)Theme.border(c,r.x(),r.y(),r.w(),r.h(),radius,Theme.alpha(Theme.ACCENT,75));
        var font=UiFont.SMALL_BOLD;
        font.drawCenteredY(c,textRenderer,font.trim(textRenderer,label,Math.max(1,r.w()-2)),r.x()+r.w()/2,r.y()+r.h()/2,on?Theme.ACCENT:Theme.TEXT);
    }
    private void drawLens(DrawContext c,HudEditorChrome.Layout ui,int mx,int my) {
        var r=ui.lens();var owner=selectedModule();if(r.w()<1||r.h()<1||owner==null)return;
        float u=ui.unit();int p=Math.max(2,Math.round(6*u)),head=Math.min(r.h(),Math.max(15,Math.round(21*u)));
        LiquidSurface.drawCompact(c,r.x(),r.y(),r.w(),r.h(),Math.min(head/2,Math.round(9*u)),.96f);
        UiFont.setScale(u);
        try {
            String title=display(owner);
            String state=HudMagnifier.status(owner);
            int close=Math.min(head,r.w()),usable=Math.max(1,r.w()-close-2*p);
            int sw=UiFont.SMALL.width(textRenderer,state);
            if(sw>usable/2)sw=0;
            int grip=Math.max(2,Math.round(3*u)),titleInset=grip*3;
            for(int col=0;col<2;col++)for(int row=0;row<3;row++)
                Theme.circle(c,r.x()+p+col*grip,r.y()+head*.5f+(row-1)*grip,Math.max(.7f,u*.7f),Theme.TEXT_DIM);
            UiFont.SMALL_BOLD.drawBaseline(c,textRenderer,UiFont.SMALL_BOLD.trim(textRenderer,title,Math.max(1,usable-sw-p-titleInset)),
                    r.x()+p+titleInset,UiFont.SMALL_BOLD.baselineInBox(r.y(),head),Theme.TEXT);
            if(sw>0)UiFont.SMALL.drawBaseline(c,textRenderer,state,r.right()-close-sw-p,UiFont.SMALL.baselineInBox(r.y(),head),Theme.TEXT_DIM);
            chip(c,"lensClose",new HudEditorChrome.Rect(r.right()-close,r.y(),close,head),"×","Скрыть крупный вид",false,mx,my,()->lensOpen=false);
        }finally{UiFont.setScale(1f);}
        int x=r.x()+p,y=r.y()+head,w=r.w()-2*p,h=r.bottom()-p-y;
        if(!ui.compactLens()&&w>0&&h>0){
            c.enableScissor(x,y,x+w,y+h);
            try{HudMagnifier.draw(c,owner,x,y,w,h,1f);}finally{c.disableScissor();}
        }
    }
    private void drawToolbar(DrawContext c,HudEditorChrome.Layout ui,HudBoardLayout board,int mx,int my) {
        var r=ui.bar();float u=ui.unit();int pad=Math.max(1,Math.round(3*u));
        LiquidSurface.drawCompact(c,r.x(),r.y(),r.w(),r.h(),Math.round(9*u),.97f);
        boolean small=r.w()/u<365;
        String[] ids={"fit","minus","zoom","plus","grid","window","preview","exit"};
        String[] labels={small?"Всё":"Вписать","−",Math.round(board.scale()*100)+"%","+",small?"#":"Сетка",
            windowed?(small?"Весь":"Развернуть"):(small?"Окно":"В окне"),small?"Вид P":"Просмотр P",small?"Выход":"Готово"};
        String[] hints={"Вписать весь HUD","Отдалить холст","Вернуть масштаб 1:1","Приблизить холст","Показать сетку · G",
            windowed?"Развернуть на весь экран":"Переключиться в оконный режим","Чистый просмотр · P. Вернуться: P, Esc или клик.","Завершить настройку HUD"};
        Runnable[] actions={()->view.fit(),()->zoom(1/1.2),()->view.oneToOne(board()),()->zoom(1.2),HudEditor::toggleGrid,
            ()->{finishGesture();windowed=!windowed;view.fit();},this::preview,this::close};
        int[] parts=small?new int[]{26,17,34,17,22,44,40,40}:new int[]{57,24,46,24,54,75,77,47};
        int total=0;for(int n:parts)total+=n;int advance=0,space=Math.max(1,r.w()-2*pad);
        UiFont.setScale(u);
        try{for(int i=0;i<ids.length;i++){
            int x=r.x()+pad+space*advance/total;advance+=parts[i];
            int w=Math.max(1,r.x()+pad+space*advance/total-x-1);
            chip(c,ids[i],new HudEditorChrome.Rect(x,r.y()+pad,w,Math.max(1,r.h()-2*pad)),labels[i],hints[i],
                i==7||i==4&&HudEditor.isGridVisible()||i==5&&windowed,mx,my,actions[i]);
        }}finally{UiFont.setScale(1f);}
    }
    private void zoom(double factor){
        var b=board();view.zoomAt(b,b.x()+b.w()*.5,b.y()+b.h()*.5,factor);
    }
    private void drawHint(DrawContext c,HudEditorChrome.Layout ui,String hint,int px,int py) {
        if(chromeDrag!=0||panButton>=0||canvasButton>=0)return;
        String line=UiFont.SMALL.trim(textRenderer,hint,Math.max(1,width-14));
        int w=Math.min(width,UiFont.SMALL.width(textRenderer,line)+10),h=16;
        int x=Math.clamp(px-w/2,0,Math.max(0,width-w)),y=py>height-36?Math.max(0,py-h-7):Math.min(height-h,py+13);
        LiquidSurface.drawCompact(c,x,y,w,h,5,.98f);UiFont.SMALL.drawBaseline(c,textRenderer,line,x+5,UiFont.SMALL.baselineInBox(y,h),Theme.TEXT);
    }

    private void drawPanel(DrawContext c,HudPanel.Frame frame,boolean gripping) {
        int w=frame.w(),h=frame.h();
        LiquidSurface.drawCompact(c,0,0,w,h,Math.min(11,h/2),.965f);
        gripHover.target(gripping||chromeDrag==1?1f:0f);
        int color=Theme.mix(Theme.TEXT_DIM,Theme.ACCENT,gripHover.value());
        Theme.rounded(c,6,6,14,14,4,Theme.ACCENT);
        VantuzLogo.draw(c,6,6,14);
        UiFont.NAME_BOLD.drawBaseline(c,textRenderer,"Vantuz",24,UiFont.NAME_BOLD.baselineInBox(3,20),Theme.TEXT);
        UiFont.SMALL.drawBaseline(c,textRenderer,"HUD",65,UiFont.SMALL.baselineInBox(3,20),color);
        int right=w-11;
        Theme.rounded(c,right-3,12,7,1,0,color);
        if(frame.collapsed()) {Theme.rounded(c,right,9,1,7,0,color);return;}
        c.fill(8,25,w-8,26,Theme.alpha(Theme.TEXT_DIM,43));
        if(navMenu||layoutMenu){
            button(c,8,29,136,"‹  Виджеты",false,()->{layoutMenu=navMenu=false;});
            if(navMenu&&parent instanceof ClickGuiScreen root){
                int y=50;for(var entry:ClickGuiTabBar.Entry.values()) if(entry!=ClickGuiTabBar.Entry.HUD){
                    button(c,8,y,136,entry.label,false,()->root.fromHud(entry));y+=ROW;
                }
            }else{
                pair(c,50,"Слева",()->pack(false),"Справа",()->pack(true));
                button(c,8,50+ROW,136,"Вернуть при входе",false,history::reset);
                button(c,8,50+2*ROW,136,"Все позиции по умолч.",false,history::resetPositions);
                pair(c,50+3*ROW,"Отменить",()->history.step(false),"Повторить",()->history.step(true));
                if(parent instanceof ClickGuiScreen)button(c,8,50+4*ROW,136,"Разделы Vantuz  ›",false,()->{layoutMenu=false;navMenu=true;});
            }
            return;
        }
        if(inspecting&&!HudEditor.selected.isEmpty()) inspector(c,h);
        else list(c,frame);
        boolean loupe=lensOpen&&selectedModule()!=null;
        if(inspecting) {
            button(c,8,h-43,136,"Крупный вид  "+(loupe?"· Вкл":"+"),loupe,this::toggleLens);
            button(c,8,h-24,136,"Готово  ·  К виджетам",true,this::backToList);
        } else {
            button(c,8,h-63,136,selectedModule()!=null?"Свойства · "+display(selectedModule()):
                HudEditor.selected.isEmpty()?"Выбери виджет":"Выровнять группу",false,()->inspecting=!HudEditor.selected.isEmpty());
            pair(c,h-44,"Раскладка",()->layoutMenu=true,"Крупный вид",this::toggleLens);
            button(c,8,h-24,136,"Завершить  ·  Esc",false,this::close);
        }
    }
    private void toggleLens(){
        if(selectedModule()==null){notifyUser("Выберите один виджет в списке или на холсте");return;}
        lensOpen=!lensOpen;
    }
    private void list(DrawContext c,HudPanel.Frame frame) {
        inspecting=false;inspectOwner=null;inspectCount=0;
        button(c,8,29,136,query.isEmpty()&&!typing?"Поиск виджетов":
            UiFont.SMALL_BOLD.tail(textRenderer,query+(typing?"|":""),132),typing,()->typing=true);
        var filtered=elements.stream().filter(e->(display(e)+" "+e.name).toLowerCase(Locale.ROOT)
            .contains(query.toLowerCase(Locale.ROOT))).toList();
        UiFont.SMALL.drawBaseline(c,textRenderer,"Виджеты",9,UiFont.SMALL.baselineInBox(47,15),Theme.TEXT_DIM);
        UiFont.SMALL.drawCenteredY(c,textRenderer,Integer.toString(filtered.size()),135,54,Theme.TEXT_DIM);
        int top=63,bottom=frame.h()-65,rows=Math.max(0,(bottom-top)/ROW);
        maxScroll=Math.max(0,filtered.size()-rows);scroll=Math.clamp(scroll,0,maxScroll);
        for(int i=0;i<rows&&i+scroll<filtered.size();i++) {
            Module e=filtered.get(i+scroll);int y=top+i*ROW;
            button(c,8,y,103,display(e),HudEditor.selected.contains(e),()->{
                if(!additive){HudEditor.selected.clear();HudEditor.selected.add(e);inspecting=true;}
                else if(!HudEditor.selected.add(e))HudEditor.selected.remove(e);
            });
            button(c,113,y,31,e.isEnabled()?"Вкл":"Выкл",e.isEnabled(),()->history.edit(e::toggle));
        }
        if(rows>0 && my>=top && my<bottom && mx>=8 && mx<145)
            widgetHelp="ЛКМ: свойства · Shift + клик: выбор группы";
        if(maxScroll>0&&rows>0){
            int span=rows*ROW,th=Math.max(7,span*rows/Math.max(1,filtered.size()));
            int y=top+(span-th)*scroll/maxScroll;c.fill(146,y,147,y+th,Theme.ACCENT);
        }
    }

    /** These two MediaPlayer rows can change without changing the inspected module. */
    private record MediaRows(int fit, boolean equalizer) {
        static MediaRows of(MediaPlayer player) {
            int fitted=player.effectiveScalePercent();
            return new MediaRows(fitted<player.mediaScale.get().intValue()?fitted:0,player.layout.is("Classic"));
        }
        int extraHeight() { return (fit>0?ROW:0)+(equalizer?ROW:0); }
    }

    private void inspector(DrawContext c,int panelHeight) {
        button(c,8,29,89,"‹  Виджеты",false,this::backToList);
        button(c,99,29,45,"Вид  P",false,this::preview);
        int count=HudEditor.selected.size();
        Module owner=count==1 ? HudEditor.selected.iterator().next() : null;
        if (owner!=inspectOwner || count!=inspectCount) inspectScroll=fixedContentHeight=0;
        inspectOwner=owner;
        inspectCount=count;

        int top=INSPECT_TOP, bottom=panelHeight-FOOTER;
        if (bottom<=top) {
            inspectMax=0;
            return;
        }
        // Clamp before drawing and registering the first frame's buttons after a resize.
        int viewport=bottom-top;
        MediaRows media=owner instanceof MediaPlayer player ? MediaRows.of(player) : null;
        int extra=media==null ? 0 : media.extraHeight();
        inspectScroll=Math.clamp(inspectScroll,0,Math.max(0,fixedContentHeight+extra-viewport));
        clipTop=top;
        clipBottom=bottom;
        c.enableScissor(7,top,145,bottom);
        int end;
        try {
            end=inspectorContents(c,owner,top-inspectScroll,media);
        } finally {
            c.disableScissor();
            clipTop=0;
            clipBottom=Integer.MAX_VALUE;
        }
        int content=Math.max(0,end-top+inspectScroll);
        fixedContentHeight=content-extra;
        inspectMax=Math.max(0,content-viewport);
        inspectScroll=Math.clamp(inspectScroll,0,inspectMax);
        if (inspectMax>0) {
            int thumb=Math.min(viewport,Math.max(8,viewport*viewport/content));
            int ty=top+(viewport-thumb)*inspectScroll/inspectMax;
            c.fill(146,top,148,bottom,Theme.alpha(Theme.TEXT_DIM,38));
            c.fill(146,ty,148,ty+thumb,Theme.ACCENT);
        }
    }

    private int inspectorContents(DrawContext c, Module owner, int y, MediaRows media) {
        if (owner==null) {
            title(c,y,"Выбрано  "+HudEditor.selected.size());
            pair(c,y+ROW,"По левому",() -> align(true,false),"По верху",() -> align(false,false));
            pair(c,y+2*ROW,"В столбец",() -> align(true,true),"В строку",() -> align(false,true));
            title(c,y+3*ROW,"Shift + клик · выбор");
            title(c,y+4*ROW,"Стрелки · сдвиг");
            return y+5*ROW;
        }
        HudBox b=HudBox.of(owner);
        title(c,y,display(owner));y+=ROW;
        widgetHelp(y,"Сбросить вид, размер и положение только выбранного виджета.");
        pair(c,y,"Приблизить",this::focusSelection,"Сбросить",()->history.resetSelected(owner));y+=ROW;
        if(owner instanceof com.he.vantuz.module.extras.Nametags tags) {
            title(c,y,"Подпись над игроком");y+=ROW;
            button(c,8,y,136,"Вид: "+tags.nameplateMode.get(),true,()->history.edit(tags.nameplateMode::cycle));y+=ROW;
            number(c,y,"Размер в игре %",tags.nameplateScale.get().intValue(),5,v->tags.nameplateScale.set((double)v));y+=ROW;
            if(tags.nameplateMode.index()!=2){toggle(c,y,"Серверный суффикс",tags.serverSuffix);y+=ROW;}
            button(c,8,y,136,"Все настройки подписи  ›",false,()->{
                restoreStatisticsOwner=owner;OverheadSettingsLink.open(client);
            });return y+ROW;
        }
        if(b==null)return y;
        HudAppearance style=b.style();
        var centerKey=com.he.vantuz.gui.statistics.StatisticsCenterEntry.binding(owner);
        if (centerKey!=null) {
            widgetHelp(y,"Открывает экран статистики, не включая виджет.");
            button(c,8,y,136,"Подробная статистика",false,() -> {
                restoreStatisticsOwner=owner;
                com.he.vantuz.gui.statistics.StatisticsCenterEntry.open(client,this);
            });
            y+=ROW;
            keyOption(c,y,"Центр",centerKey);
            y+=ROW;
        }
        if (owner instanceof com.he.vantuz.module.extras.TargetHUD target) {
            button(c,8,y,136,"Вид: "+target.layout.get(),false,()->history.edit(()->b.resize(target.layout::cycle)));
            y+=ROW;
        }
        if (owner instanceof MediaPlayer player) {
            y=mediaOptions(c,y,player,b,media);
            y+=4;
        } else {
            y=positionOptions(c,y,b);
            boolean regular=owner instanceof HudWidget widget && !widget.hasOwnScale();
            NumberSetting scale=style.zoom!=null ? style.zoom :
                    owner.settings.get(regular?"Widget Scale":"Scale") instanceof NumberSetting n ? n : null;
            if (scale!=null) {
                int factor=regular?100:1;
                number(c,y,"Размер в игре %",Math.round(scale.get().floatValue()*factor),5,
                        v -> b.resize(() -> scale.set(v/(double)factor)));
                y+=ROW;
            }
        }
        if (owner instanceof com.he.vantuz.module.render.StatisticsHud stats) {
            widgetHelp(y,SettingHints.of(stats.layout.name));
            button(c,8,y,136,"Вид: "+stats.layout.get(),false,() -> history.edit(() -> b.resize(stats.layout::cycle)));
            y+=ROW;
            widgetHelp(y,SettingHints.of(stats.currentOnly.name));
            toggle(c,y,"Текущий сервер",stats.currentOnly);
            y+=ROW;
            for (int i=0;i<stats.rows.length;i++) {
                widgetHelp(y,SettingHints.of(stats.rows[i].name));
                toggle(c,y,com.he.vantuz.module.render.StatisticsHud.label(i),stats.rows[i]);
                y+=ROW;
            }
        }
        if (owner instanceof com.he.vantuz.module.render.FightTracker fight) {
            button(c,8,y,136,"Вид: "+fight.layout.get(),false,() -> history.edit(() -> b.resize(fight.layout::cycle)));
            y+=ROW;
            keyOption(c,y,"Запись боя",fight.recordBind);
            y+=ROW;
            toggle(c,y,"Поменять стороны",fight.swapped);
            toggle(c,y+ROW,"Головы",fight.heads);
            toggle(c,y+2*ROW,"Ники",fight.names);
            toggle(c,y+3*ROW,"Время",fight.time);
            y+=4*ROW;
            for (int i=0;i<fight.rows.length;i++) {
                toggle(c,y,com.he.vantuz.module.render.FightTracker.label(i),fight.rows[i]);
                y+=ROW;
            }
            y=fightColor(c,y,"Цвет игрока",fight.selfColor);
            y=fightColor(c,y,"Цвет противника",fight.opponentColor);
            y=fightColor(c,y,"Цвет тотемов",fight.totemColor);
        }
        title(c,y,"Карточка");
        y+=ROW;
        number(c,y,"Фон %",style.opacity.get().intValue(),5,v -> style.opacity.set((double)v));
        number(c,y+ROW,"Радиус",style.radius.get().intValue(),1,v -> style.radius.set((double)v));
        number(c,y+2*ROW,"Контур",style.border.get().intValue(),1,v -> style.border.set((double)v));
        int[] colors={0, Theme.ACCENT, 0xFF080B10, 0xFF213949, 0xFF452638, 0xFF183B31};
        int swatches=y+3*ROW;
        if (swatches+ROW>clipTop && swatches<clipBottom) {
            for (int i=0;i<colors.length;i++) {
                int color=colors[i], x=8+i*23;
                button(c,x,swatches,21,i==0?"Т":"",style.tint.get()==color,
                        () -> history.edit(() -> style.tint.set(color)));
                if (i!=0) Theme.rounded(c,x+3,swatches+3,15,11,3,color);
                if (style.tint.get()==color) Theme.border(c,x,swatches,21,17,4,Theme.ACCENT);
            }
        }
        toggle(c,y+4*ROW,"Блокировка  L",style.locked);
        button(c,8,y+5*ROW,136,owner.isEnabled()?"Выключить":"Включить", owner.isEnabled(),
                () -> history.edit(owner::toggle));
        return y+6*ROW;
    }

    private void widgetHelp(int y,String hint) {
        if (hint!=null && mx>=8 && mx<144 && my>=Math.max(y,clipTop) && my<Math.min(y+ROW-1,clipBottom))
            widgetHelp=hint;
    }

    private void keyOption(DrawContext c,int y,String title,com.he.vantuz.setting.KeybindSetting key) {
        widgetHelp(y,"Клик для назначения. Esc отменяет выбор, × снимает привязку.");
        String label=widgetKeyCapture==key?"Нажмите клавишу":title+": "+(key.isBound()?key.displayValue():"нет");
        button(c,8,y,112,label,widgetKeyCapture==key,() -> widgetKeyCapture=key);
        button(c,122,y,22,"×",false,() -> {
            key.set(GLFW_KEY_UNKNOWN);
            widgetKeyCapture=null;
        });
    }

    private int fightColor(DrawContext c,int y,String label,com.he.vantuz.setting.ColorSetting color) {
        boolean open=fightColorEdit==color;
        button(c,8,y,107,(open?"− ":"+ ")+label,open,() -> fightColorEdit=open?null:color);
        if (y+ROW-1>clipTop && y<clipBottom) Theme.rounded(c,119,y+4,25,11,3,Theme.alpha(color.get(),255));
        y+=ROW;
        if (!open) return y;
        number(c,y,"Красный",color.red(),5,v -> color.setChannel(0,v));
        number(c,y+ROW,"Зелёный",color.green(),5,v -> color.setChannel(1,v));
        number(c,y+2*ROW,"Синий",color.blue(),5,v -> color.setChannel(2,v));
        return y+3*ROW;
    }

    private int mediaOptions(DrawContext c,int y,MediaPlayer player,HudBox b,MediaRows rows) {
        title(c,y,"Оформление");
        y+=ROW;
        layoutChoice(c,8,y,42,"Classic",player,b);
        layoutChoice(c,52,y,50,"Compact",player,b);
        layoutChoice(c,104,y,40,"Cover",player,b);
        y+=ROW;
        number(c,y,"Размер в игре %",player.mediaScale.get().intValue(),5,
                v -> b.resize(() -> player.mediaScale.set((double)v)));
        y+=ROW;
        if (rows.fit()>0) {
            title(c,y,"Вписано до "+rows.fit()+"%");
            y+=ROW;
        }
        // Put positioning above secondary playback options so small windows need less scrolling.
        y=positionOptions(c,y,b);
        title(c,y,"Музыка");
        y+=ROW;
        if (rows.equalizer()) {
            toggle(c,y,"Эквалайзер",player.equalizer);
            y+=ROW;
        }
        toggle(c,y,"Обложка",player.showCover);
        number(c,y+ROW,"Угол обложки",player.coverRadius.get().intValue(),1,
                v -> player.coverRadius.set((double)v));
        toggle(c,y+2*ROW,"Цвет из обложки",player.albumColors);
        toggle(c,y+3*ROW,"Прогресс",player.showProgress);
        toggle(c,y+4*ROW,"Время",player.showTime);
        toggle(c,y+5*ROW,"Без музыки скрыть",player.hideWithoutMusic);
        toggle(c,y+6*ROW,"Плавная смена",player.smoothTrack);
        toggle(c,y+7*ROW,"Сворачивать на паузе",player.autoCollapse);
        return y+8*ROW;
    }

    private void layoutChoice(DrawContext c,int x,int y,int width,String layout,MediaPlayer player,HudBox b) {
        button(c,x,y,width,layout,player.layout.is(layout),
                () -> history.edit(() -> b.resize(() -> player.layout.set(layout))));
    }

    private void toggle(DrawContext c,int y,String label,BoolSetting setting) {
        if (y+ROW-1<=clipTop || y>=clipBottom) return;
        boolean on=setting.get();
        button(c,8,y,136,"",on,() -> history.edit(setting::toggle));
        UiFont.SMALL.drawBaseline(c,textRenderer,UiFont.SMALL.trim(textRenderer,label,105),13,
                UiFont.SMALL.baselineInBox(y,ROW),on?Theme.TEXT:Theme.TEXT_DIM);
        Theme.rounded(c,120,y+4,18,9,4,on?Theme.alpha(Theme.ACCENT,95):Theme.HEADER);
        Theme.circle(c,on?133:125,y+8.5f,3.2f,on?Theme.ACCENT:Theme.TEXT_DIM);
    }

    private int positionOptions(DrawContext c,int y,HudBox b) {
        title(c,y,"Положение");
        number(c,y+ROW,"Сдвиг X",b.dx(),1,x -> b.offset(x,b.dy()));
        number(c,y+2*ROW,"Сдвиг Y",b.dy(),1,v -> b.offset(b.dx(),v));
        int controls=y+3*ROW;
        button(c,8,controls,44,"По X",false,() -> history.edit(() -> b.center(true,false)));
        button(c,54,controls,44,"По Y",false,() -> history.edit(() -> b.center(false,true)));
        button(c,100,controls,44,"В центр",false,() -> history.edit(() -> b.center(true,true)));
        title(c,y+4*ROW,"Привязка");
        int gridY=y+5*ROW;
        int active=b.anchorIndex();
        for (int i=0;i<9;i++) {
            int index=i;
            int x=8+22*(i%3);
            int top=gridY+ROW*(i/3);
            button(c,x,top,20,"",active==i,() -> history.edit(() -> b.anchor(index)));
            if (top+ROW>clipTop && top<clipBottom) {
                boolean over=mx>=x && mx<x+20 && my>=Math.max(top,clipTop) && my<Math.min(top+ROW-1,clipBottom);
                Theme.rounded(c,x+7,top+5,6,6,2,
                        active==i || over ? Theme.ACCENT : Theme.TEXT_DIM);
            }
        }
        String row=active<0?"Прежняя":ANCHOR_ROWS[active/3];
        String col=active<0?"позиция":ANCHOR_COLS[active%3];
        UiFont.SMALL.drawCenteredY(c,textRenderer,row,106,gridY+17,Theme.TEXT);
        UiFont.SMALL.drawCenteredY(c,textRenderer,col,106,gridY+32,Theme.TEXT_DIM);
        return gridY+3*ROW;
    }

    private void align(boolean vertical,boolean distribute) {
        history.edit(() -> HudArrange.line(vertical,distribute));
    }

    private void pack(boolean right) {
        history.edit(() -> {
            if (HudEditor.boxes().isEmpty()) {
                notice="Сначала включи виджеты";
                noticeUntil=System.currentTimeMillis()+2200;
                return;
            }
            int count=HudArrange.pack(right,6);
            notice=count==0?"Раскладка применена":"Не поместилось: "+count;
            noticeUntil=System.currentTimeMillis()+2200;
        });
        collapsed=!HudEditor.boxes().isEmpty();
    }

    private void finishGesture() {
        chromeDrag=0;panButton=-1;
        if(canvasButton<0)return;
        canvasButton=-1;dragging=false;HudEditor.release();history.end();
    }
    private void togglePanel() {finishGesture();buttons.clear();chrome.clear();typing=false;collapsed=!collapsed;}
    private void backToList() {
        finishGesture();buttons.clear();typing=inspecting=collapsed=false;
        layoutMenu=navMenu=false;inspectOwner=null;inspectCount=inspectScroll=inspectMax=0;
        history.saveIfChanged();
    }
    private void preview() {
        finishGesture();typing=false;buttons.clear();chrome.clear();HudEditor.previewOnly=!HudEditor.previewOnly;
    }
    private void startPan(Click click){panButton=click.button();panX=click.x();panY=click.y();}
    @Override public boolean mouseClicked(Click click,boolean doubled) {
        if(escape.closing()||chromeDrag!=0||canvasButton>=0||panButton>=0)return true;
        if(HudEditor.previewOnly){preview();return true;}
        widgetKeyCapture=null;typing=false;additive=(click.modifiers()&GLFW_MOD_SHIFT)!=0;
        double x=click.x(),y=click.y();int key=click.button();
        var ui=chromeShape();var left=ui.left();var lens=ui.lens();var bar=ui.bar();
        for(Control control:chrome)if(control.hit(x,y) && (control.id.equals("fold")?left.has(x,y):
            control.id.equals("lensClose")?lens.has(x,y):bar.has(x,y))){
            if(key==GLFW_MOUSE_BUTTON_LEFT){chrome.clear();control.action.run();}
            return true;
        }
        if(bar.has(x,y))return true;
        if(lens.has(x,y)) {
            if(key==GLFW_MOUSE_BUTTON_LEFT&&y<lens.y()+Math.max(15,Math.round(21*ui.unit()))){
                chromeDrag=2;gripX=x-lens.x();gripY=y-lens.y();
            }
            return true;
        }
        if(left.has(x,y)) {
            if(key!=GLFW_MOUSE_BUTTON_LEFT)return true;
            double lx=(x-left.x())/ui.unit(),ly=(y-left.y())/ui.unit();
            if(ly<25){
                if(lx>(left.w()/ui.unit())-30)togglePanel();
                else {chromeDrag=1;gripX=x-left.x();gripY=y-left.y();}
            } else if(!ui.folded()) for(Button b:buttons)if(b.hit(lx,ly)){buttons.clear();b.action.run();break;}
            return true;
        }
        var b=board();if(!b.inViewport(x,y))return false;
        if(key==GLFW_MOUSE_BUTTON_MIDDLE){startPan(click);return true;}
        if(key!=GLFW_MOUSE_BUTTON_LEFT&&key!=GLFW_MOUSE_BUTTON_RIGHT)return false;
        if(!b.inside(x,y)){
            if(key==GLFW_MOUSE_BUTTON_LEFT)startPan(click);
            return true;
        }
        // Empty background is a camera gesture, not a selection change or an Undo operation.
        var old=List.copyOf(HudEditor.selected);
        boolean hit=HudEditor.select(b.realX(x),b.realY(y),additive);
        if(!hit){
            HudEditor.selected.addAll(old);if(key==GLFW_MOUSE_BUTTON_LEFT)startPan(click);return true;
        }
        history.begin();canvasButton=key;dragging=key==GLFW_MOUSE_BUTTON_LEFT;
        inspecting=!HudEditor.selected.isEmpty();layoutMenu=navMenu=typing=false;
        if(key==GLFW_MOUSE_BUTTON_RIGHT)collapsed=false;
        buttons.clear();return true;
    }
    @Override public boolean mouseDragged(Click click,double dx,double dy) {
        if(chromeDrag!=0&&click.button()==GLFW_MOUSE_BUTTON_LEFT){
            desktop.move(chromeDrag==2,chromeShape(),width,click.x()-gripX,click.y()-gripY);return true;
        }
        if(click.button()==panButton){view.pan(board(),click.x()-panX,click.y()-panY);panX=click.x();panY=click.y();return true;}
        if(dragging&&click.button()==canvasButton){
            var b=board();HudEditor.drag(b.realX(click.x()),b.realY(click.y()));
        }
        return true;
    }
    @Override public boolean mouseReleased(Click click) {
        if(chromeDrag!=0&&click.button()==GLFW_MOUSE_BUTTON_LEFT){
            desktop.move(chromeDrag==2,chromeShape(),width,click.x()-gripX,click.y()-gripY);chromeDrag=0;
        }else if(click.button()==panButton)panButton=-1;
        else if(click.button()==canvasButton)finishGesture();
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(chromeDrag!=0||canvasButton>=0||panButton>=0||HudEditor.previewOnly)return true;
        var ui=chromeShape();
        if(ui.bar().has(x,y)||ui.lens().has(x,y))return true;
        if(ui.left().has(x,y)){
            int dir=(int)Math.signum(vertical);double ly=(y-ui.left().y())/ui.unit();
            if(!ui.folded()&&!layoutMenu&&!navMenu){
                if(inspecting&&ly>=INSPECT_TOP&&ly<ui.logicalH()-FOOTER)
                    inspectScroll=Math.clamp(inspectScroll-dir*2*ROW,0,inspectMax);
                else if(!inspecting)scroll=Math.clamp(scroll-dir,0,maxScroll);
            }
            return true;
        }
        var b=board();
        if(b.inViewport(x,y)&&Double.isFinite(vertical))view.zoomAt(b,x,y,Math.pow(1.2,Math.clamp(vertical,-10,10)));
        return true;
    }

    @Override public boolean charTyped(CharInput input) {
        if (typing) {
            String next=HudEditorChrome.appendSearch(query,input.asString());
            if(!next.equals(query)){query=next;scroll=0;}
        }
        return true;
    }

    @Override public boolean keyPressed(KeyInput input) {
        int key=input.key();
        if (widgetKeyCapture!=null) {
            if (key==GLFW_KEY_ESCAPE) {
                widgetKeyCapture=null;
                escape.blockUntilRelease();
            } else if (com.he.vantuz.gui.statistics.StatisticsCenterEntry.validKey(key) && held.add(key)) {
                widgetKeyCapture.set(key);
                widgetKeyCapture=null;
            }
            return true;
        }
        if (key==GLFW_KEY_ESCAPE) {
            switch (escape.press(typing,HudEditor.previewOnly,inspecting||navMenu||layoutMenu)) {
                case BLUR -> typing=false;
                case PREVIEW -> preview();
                case LIST -> backToList();
                case NONE -> { }
            }
            return true;
        }
        if (escape.closing()) return true;
        boolean first=held.add(key);
        if (typing) {
            if (key==GLFW_KEY_ENTER || key==GLFW_KEY_KP_ENTER) typing=false;
            if (key==GLFW_KEY_BACKSPACE && !query.isEmpty()) query=query.substring(0,query.offsetByCodePoints(query.length(),-1));
            return true;
        }
        if (HudEditor.previewOnly) {
            if (first && key==GLFW_KEY_P) preview();
            return true;
        }
        if (first && key==GLFW_KEY_H) { togglePanel(); return true; }
        if (first && key==GLFW_KEY_P) { preview(); return true; }
        if (chromeDrag!=0 || panButton>=0 || canvasButton>=0) return true;
        int dx=key==GLFW_KEY_LEFT?-1:key==GLFW_KEY_RIGHT?1:0;
        int dy=key==GLFW_KEY_UP?-1:key==GLFW_KEY_DOWN?1:0;
        if (dx!=0 || dy!=0) history.edit(() -> HudArrange.nudge(dx,dy));
        if (!first) return true;
        if ((input.modifiers() & GLFW_MOD_CONTROL)!=0 && (key==GLFW_KEY_Z || key==GLFW_KEY_Y))
            history.step(key==GLFW_KEY_Y);
        if (key==GLFW_KEY_G) HudEditor.toggleGrid();
        if (key==GLFW_KEY_L) history.edit(() -> {
            for (Module owner:HudEditor.selected) {
                HudBox b=HudBox.of(owner);
                if (b!=null) b.style().locked.toggle();
            }
        });
        return true;
    }

    @Override public boolean keyReleased(KeyInput input) {
        held.remove(input.key());
        if (input.key()==GLFW_KEY_ESCAPE && escape.release()) close();
        return true;
    }

    @Override public void removed() {
        finishGesture();
        buttons.clear(); chrome.clear();
        held.clear();
        escape.release();
        widgetKeyCapture=null;
        HudMagnifier.watch(null);HudEditor.setOpen(false);
        history.saveIfChanged();
    }

    @Override public void close() { client.setScreen(parent); }
    @Override public boolean shouldPause() { return false; }
}
