package com.he.vantuz.gui;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.gui.CrosshairEditorLayout.Box;
import com.he.vantuz.gui.crosshair.CrosshairFrame;
import com.he.vantuz.gui.crosshair.CrosshairRenderer;
import com.he.vantuz.gui.crosshair.CrosshairStore;
import com.he.vantuz.gui.statistics.CenterData;
import com.he.vantuz.module.Module;
import com.he.vantuz.module.render.Crosshair;
import com.he.vantuz.statistics.Statistics;
import com.he.vantuz.util.Lang;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import static com.he.vantuz.gui.LiquidCrosshairControls.Range;

/** Right column of the shared glass window. Pointer hits use the exact painted and clipped areas. */
final class LiquidInspector {
    // material_icons_outlined.otf: push_pin, fullscreen (both in the bundled cmap).
    private static final String PIN_ICON = "\uf10d", EXPAND_ICON = "\ue5d0";
    private static final Box EMPTY=new Box(0,0,0,0);
    private record Hit(Box rect,Runnable action,String hint) {}
    private record Slide(Box rect,Range range) {}
    private final List<Hit> hits=new ArrayList<>(18);
    private final List<Slide> sliders=new ArrayList<>(3);
    private ModuleCard selected;
    private Box panel=EMPTY, body=EMPTY;
    private final LiquidControls.Motion outlineMotion=new LiquidControls.Motion(false), dotMotion=new LiquidControls.Motion(false);
    private int scroll,maxScroll;
    private boolean pinned,listening,colorEdit,colorReplace,rowsHeld;
    private String hex="";
    private Slide captured;
    private long pulse;
    private GuiMetrics metrics=GuiMetrics.of(1);
    private Consumer<String> choose;

    Module module(){return selected==null?null:selected.module();}
    /** Same rounded rect as Frame.b(22,60,280,110); if scrolled, don't paint outside its body clip. */
    LiquidSurface.Preview worldPreview(GuiMetrics m,int panelX,int panelY,int bottom) {
        if(!(module() instanceof Crosshair)||scroll!=0)return null;
        int x=panelX+m.dp(22),y=panelY+m.dp(60);
        int width=m.dp(302)-m.dp(22),height=m.dp(170)-m.dp(60);
        if(width<=0||height<=0||y+height>bottom-m.dp(2))return null;
        return new LiquidSurface.Preview(x,y,width,height,m.radius(16));
    }
    boolean pinned(){return pinned;}
    void select(ModuleCard card,boolean pin) {
        ModuleCard next=card==selected&&!pin?null:card;
        if(selected!=null){selected.cancelInteractions();selected.setExpanded(false);}
        cancelInput(); selected=next; pinned=next!=null&&pin;
        if(next!=null)next.setExpanded(true);
        scroll=maxScroll=0; pulse=0; invalidateHits();
    }
    void categoryChanged(){if(!pinned)select(null,false);else cancelInput();}
    void cancelInput(){
        captured=null;rowsHeld=false;listening=false;colorEdit=false;
        if(selected!=null)selected.cancelInteractions();
        invalidateHits();
    }
    private void invalidateHits(){hits.clear();sliders.clear();panel=body=EMPTY;choose=null;}
    private static Box clip(Box a,Box b){
        int x=Math.max(a.x(),b.x()),y=Math.max(a.y(),b.y());
        return new Box(x,y,Math.max(0,Math.min(a.right(),b.right())-x),Math.max(0,Math.min(a.bottom(),b.bottom())-y));
    }
    private static Box entryBox(int x,int y,int w,int h){return new Box(x,y,Math.max(0,w),Math.max(0,h));}
    void draw(DrawContext c,TextRenderer renderer,GuiMetrics m,int x,int y,int w,int h,int mx,int my,
              String activeAccountName,Collection<String> favorites,Collection<String> recent,Consumer<String> open) {
        hits.clear();sliders.clear();choose=open;
        metrics=m;panel=entryBox(x,y,w,h);
        if(w<4||h<4){body=EMPTY;return;}
        c.enableScissor(x,y,x+w,y+h);
        Frame f=new Frame(c,renderer,m,mx,my,x,y,w);
        try{
            c.fill(x,y,x+1,y+h,Theme.alpha(0xffffff,40));
            f.header();
            body=entryBox(x+1,y+m.dp(60),w-2,h-m.dp(62));
            if(body.w()<=1||body.h()<=1)return;
            int content;
            if(selected==null)content=m.dp(425);
            else if(module() instanceof Crosshair)content=m.dp(460);
            else content=m.dp(46)+selected.layoutRowsAt(m,body.x(),body.y()+m.dp(46),body.w());
            maxScroll=Math.max(0,content-body.h());scroll=Math.clamp(scroll,0,maxScroll);
            c.enableScissor(body.x(),body.y(),body.right(),body.bottom());
            try{
                if(selected==null)f.summary(activeAccountName,favorites,recent);
                else if(module() instanceof Crosshair)f.crosshair();
                else {
                    f.description();
                    selected.layoutRowsAt(m,body.x(),body.y()+m.dp(46)-scroll,body.w());
                    selected.renderRows(c,body.contains(mx,my)?mx:Integer.MIN_VALUE,body.contains(mx,my)?my:Integer.MIN_VALUE,renderer);
                }
            }finally{c.disableScissor();}
            if(maxScroll>0){
                int bh=Math.max(m.dp(18),Math.round(body.h()*(body.h()/(float)(body.h()+maxScroll))));
                int yy=body.y()+Math.round((body.h()-bh)*(scroll/(float)maxScroll));
                Theme.rounded(c,body.right()-m.dp(3),yy,Math.max(1,m.dp(2)),bh,1,Theme.alpha(LiquidControls.DIM,100));
            }
        }finally{c.disableScissor();f.c=null;f.tr=null;}
    }
    private final class Frame {
        DrawContext c;TextRenderer tr;final GuiMetrics g;final int mx,my,x,y,w;
        Frame(DrawContext c,TextRenderer tr,GuiMetrics g,int mx,int my,int x,int y,int w){
            this.c=c;this.tr=tr;this.g=g;this.mx=mx;this.my=my;this.x=x;this.y=y;this.w=w;
        }
        // Positions relative to the 323 px details column. Final body edge comes from the shell.
        int dx(int value){return x+g.dp(value);}
        int dy(int value){return y+g.dp(value);}
        Box box(int xx,int yy,int ww,int hh){return entryBox(dx(xx),dy(yy),dx(xx+ww)-dx(xx),dy(yy+hh)-dy(yy));}
        Box b(int xx,int yy,int ww,int hh){var q=box(xx,yy,ww,hh);return new Box(q.x(),q.y()-scroll,q.w(),q.h());}
        void fill(Box a,int r,int color){Theme.rounded(c,a.x(),a.y(),a.w(),a.h(),g.radius(r),color);}
        void stroke(Box a,int r,int color){Theme.border(c,a.x(),a.y(),a.w(),a.h(),g.radius(r),color);}
        void label(Box a,UiFont font,String s,int color,boolean center){
            if(a.w()<=0||s==null||s.isEmpty())return;
            s=font.trim(tr,s,a.w());
            if(center)font.drawCenteredY(c,tr,s,a.cx(),a.cy(),color);
            else font.drawBaseline(c,tr,s,a.x(),font.baselineInBox(a.y(),a.h()),color);
        }
        void chip(Box a,String s,boolean on,Runnable action,String hint,Box scope){
            chip(a,UiFont.CENTER_12,s,on,action,hint,scope);
        }
        void chip(Box a,UiFont font,String s,boolean on,Runnable action,String hint,Box scope){
            Box hit=clip(a,scope);boolean hot=hit.contains(mx,my);
            fill(a,9,Theme.alpha(on?Theme.ACCENT:0xffffff,on?(hot?66:48):hot?39:19));
            stroke(a,9,Theme.alpha(on?Theme.ACCENT:0xffffff,on?115:37));
            label(a.padX(g.dp(3)),font,s,on?Theme.ACCENT:Theme.TEXT,true);
            register(hit,action,hint);
        }
        void register(Box hit,Runnable action,String hint){if(hit.w()>0&&hit.h()>0)hits.add(new Hit(hit,action,hint));}
        void header(){
            if(selected==null){label(box(22,18,273,32),UiFont.CENTER_18,"Моя сводка",Theme.TEXT,false);return;}
            int maxName=module() instanceof Crosshair?114:135;
            int nameW=Math.min(g.dp(maxName),UiFont.CENTER_18.width(tr,module().name));
            label(entryBox(dx(22),dy(18),nameW,g.dp(32)),UiFont.CENTER_18,module().name,Theme.TEXT,false);
            int start=dx(22)+nameW+g.dp(7),end=dx(230);
            String key=listening?"Нажми…":module().bind.isBound()?module().bind.displayValue():"Бинд";
            int bw=Math.min(Math.max(0,end-start),UiFont.CENTER_12.width(tr,key)+g.dp(15));
            chip(entryBox(start,dy(21),bw,g.dp(26)),key,listening,()->{selected.cancelInteractions();colorEdit=false;listening=!listening;},"Назначить клавишу. Delete очищает, Esc отменяет.",panel);
            chip(box(242,20,27,27),UiFont.CROSS_ICON,PIN_ICON,pinned,()->pinned=!pinned,
                    pinned?"Открепить параметры":"Закрепить параметры при смене категории",panel);
            chip(box(275,20,27,27),"×",false,()->select(null,false),"Закрыть параметры и вернуться к сводке",panel);
        }
        void description(){
            String s=Lang.hint(module().name);
            if(s==null||s.isBlank())s=module().description;
            label(b(22,60,278,34),UiFont.CENTER_12,s,LiquidControls.DIM,false);
            Box hit=clip(b(22,60,278,34),body);
            register(hit,()->{},s);
        }
        void summary(String account,Collection<String> favs,Collection<String> recent) {
            var snap=Statistics.allSnapshot();
            CenterData.Counts counts=snap.available()?snap.lifetime().get(""):null;
            var hero=b(22,60,280,182);
            fill(hero,16,Theme.alpha(0x182439,87));stroke(hero,16,Theme.alpha(0xffffff,43));
            var banner=b(23,61,278,50);
            fill(banner,15,Theme.alpha(Theme.ACCENT,28));
            var face=b(34,88,37,37);fill(face,8,Theme.alpha(Theme.SURFACE,235));
            var mc=MinecraftClient.getInstance();
            if(mc.player!=null&&mc.player.getName().getString().equals(account))PlayerSkinDrawer.draw(c,mc.player.getSkin(),face.x(),face.y(),face.w());
            else label(face,UiFont.CENTER_16,"•",LiquidControls.DIM,true);
            label(b(34,130,253,23),UiFont.CENTER_16,account==null||account.isBlank()?"Нет аккаунта":account,Theme.TEXT,false);
            var all=VantuzClient.MODULES==null?List.<Module>of():VantuzClient.MODULES.all();
            int enabled=0;for(Module module:all)if(module.isEnabled())enabled++;
            label(b(34,153,252,18),UiFont.CENTER_12,enabled+" активных из "+all.size(),LiquidControls.DIM,false);
            String[] titles={"Боёв","Побед","K/D"};
            String[] value={metric(counts==null?-1:counts.fightCount()),metric(counts==null?-1:counts.wins()),
                    counts==null?"—":LiquidCrosshairControls.kd(counts.kills(),counts.deaths())};
            for(int i=0;i<3;i++){
                label(b(30+i*87,180,83,27),UiFont.CENTER_18,value[i],Theme.TEXT,true);
                label(b(30+i*87,205,83,16),UiFont.CENTER_12,titles[i],LiquidControls.DIM,true);
            }
            String state=!snap.available()?"Нет данных":snap.incomplete()?"Данные неполные":"Все аккаунты";
            label(b(32,223,258,14),UiFont.SMALL,state,snap.incomplete()?Theme.WARNING:LiquidControls.DIM,true);
            int yy=254;
            yy=links(yy,"Избранное",favs,"Нажми звёздочку у модуля");
            links(yy+6,"Недавние",recent,"Ещё не открывали модули");
        }
        int links(int yy,String title,Collection<String> names,String empty){
            label(b(22,yy,280,20),UiFont.CENTER_13_BOLD,title,LiquidControls.DIM,false); yy+=23;
            int i=0;
            if(names!=null)for(String name:names){
                if(i==3)break;
                if(name==null||name.isBlank()||!known(name))continue;
                chip(b(22,yy,280,24),name,false,()->{if(choose!=null)choose.accept(name);},"Открыть настройки "+name,body);
                yy+=28;i++;
            }
            if(i==0){label(b(22,yy,280,22),UiFont.CENTER_12,empty,LiquidControls.DIM,false);yy+=26;}
            return yy;
        }
        void crosshair(){
            var store=CrosshairStore.get();var s=store.current();
            var view=b(22,60,280,110);
            fill(view,16,Theme.alpha(0x061526,70));stroke(view,16,Theme.alpha(0xffffff,68));
            c.enableScissor(view.x(),view.y(),view.right(),view.bottom());
            try{
                long now=System.nanoTime();double age=pulse==0?-1:(now-pulse)/1e6;
                CrosshairRenderer.draw(c,view.cx(),view.cy(),Math.max(.25,2*g.u),s,
                        new CrosshairFrame(Theme.ACCENT,false,false,0,age<0?1:Math.min(1,age/750),age,now/1e6),store.image(s));
            }finally{c.disableScissor();}
            register(clip(view,body),()->pulse=System.nanoTime(),"Проверить прицел, не меняя состояние модуля");
            label(b(33,145,128,18),UiFont.SMALL_BOLD,"Предпросмотр",Theme.TEXT,false);
            chip(b(265,68,28,26),UiFont.CROSS_ICON,EXPAND_ICON,false,()->{var mc=MinecraftClient.getInstance();mc.setScreen(new LiquidCrosshairWorldPreview(mc.currentScreen));},"Развернуть поверх мира",body);
            for(int i=0;i<4;i++){final int id=LiquidCrosshairControls.FORMS[i];
                chip(b(22+i*70,181,68,29),LiquidCrosshairControls.LABELS[i],s.integer("shape")==id,
                        ()->update("shape",id),"Выбрать форму "+LiquidCrosshairControls.LABELS[i],body);}
            int i=0;
            for(var range:Range.values()){
                int yy=220+i++*44;
                label(b(22,yy,172,18),UiFont.CENTER_12,range.label,Theme.TEXT,false);
                var value=b(203,yy,98,18);
                UiFont.CENTER_12.drawRightBaseline(c,tr,LiquidCrosshairControls.value(s.number(range.field))+" px",value.right(),UiFont.CENTER_12.baselineInBox(value.y(),value.h()),Theme.ACCENT);
                Box track=b(22,yy+25,280,4),target=clip(b(22,yy+17,280,20),body);
                float f=(float)Math.clamp((s.number(range.field)-range.min)/(range.max-range.min),0,1);
                LiquidControls.slider(c,track.x(),track.y(),track.w(),track.h(),f,
                        target.contains(mx,my)||captured!=null&&captured.range()==range,true);
                sliders.add(new Slide(target,range));
            }
            toggle(355,"Обводка","outline",s.flag("outline"));
            toggle(384,"Точка в центре","dot",s.flag("dot"));
            label(b(22,412,120,28),UiFont.CENTER_12,"Цвет прицела",Theme.TEXT,false);
            chip(b(153,413,97,26),"Цвет темы",s.integer("mode")==1,()->{colorEdit=false;update("mode",1);},"Использовать текущий цвет темы",body);
            var sw=b(261,414,39,24);
            fill(sw,10,s.integer("mode")==1?Theme.ACCENT:s.color("color"));stroke(sw,10,Theme.alpha(0xffffff,145));
            register(clip(sw,body),()->{listening=false;hex=store.current().text("color").substring(1);colorEdit=true;colorReplace=true;},"Задать свой цвет #RRGGBB",body);
            chip(b(22,450,280,31),"Сбросить быстрые настройки",false,()->store.setCurrent(LiquidCrosshairControls.reset(store.current())),"Не меняет бинд, пресеты и расширенные эффекты",body);
            chip(b(22,490,280,27),"Полный редактор · PNG и пресеты",false,()->CrosshairSettingsLink.open(MinecraftClient.getInstance()),"Расширенные формы, пользовательские PNG, импорт и экспорт",body);
            if(colorEdit){
                var field=b(145,410,156,32);fill(field,8,0xff253248);stroke(field,8,Theme.ACCENT);
                label(field.padX(g.dp(4)),UiFont.CENTER_13_BOLD,"#"+hex+"  ↵",Theme.TEXT,true);
            }
        }
        void toggle(int yy,String name,String key,boolean on){
            label(b(22,yy,198,24),UiFont.CENTER_12,name,Theme.TEXT,false);
            var knob=b(264,yy+2,37,20);
            var motion=key.equals("outline")?outlineMotion:dotMotion;
            LiquidControls.toggle(c,knob.x(),knob.y(),knob.w(),knob.h(),motion.at(on,System.nanoTime(),
                    LiquidAppearance.snapshot().animationMs()),knob.contains(mx,my),false,true);
            register(clip(b(22,yy,280,24),body),()->update(key,!CrosshairStore.get().current().flag(key)),name);
        }
        void register(Box hit,Runnable action,String hint,Box scope){register(clip(hit,scope),action,hint);}
    }
    private static boolean known(String name) {
        if(VantuzClient.MODULES==null)return false;
        for(var m:VantuzClient.MODULES.all())if(m.name.equals(name))return true;
        return false;
    }
    private static String metric(long n){return n<0?"—":Long.toString(n);}
    private static void update(String field,Object value){var store=CrosshairStore.get();store.setCurrent(store.current().with(field,value));}
    private void sample(double x){if(captured!=null){var b=captured.rect();update(captured.range().field,captured.range().sample((x-b.x())/Math.max(1,b.w()-1.0)));}}
    boolean click(Click event){
        double x=event.x(),y=event.y();
        if(!panel.contains(x,y)){
            listening=false;colorEdit=false;captured=null;rowsHeld=false;
            if(selected!=null)selected.cancelInteractions();
            return false;
        }
        if(colorEdit){colorEdit=false;return true;}
        if(listening){listening=false;return true;}
        captured=null;rowsHeld=false;
        if(event.button()==0){
            for(var s:sliders)if(s.rect().contains(x,y)){captured=s;sample(x);return true;}
            for(int i=hits.size()-1;i>=0;i--){var h=hits.get(i);if(h.rect().contains(x,y)){
                if(selected!=null)selected.cancelInteractions();
                h.action().run();return true;
            }}
        }
        if(selected!=null && !(module() instanceof Crosshair) && body.contains(x,y))
            rowsHeld=selected.clickRows(x,y,event.button());
        return true;
    }
    boolean drag(Click e){if(captured!=null){sample(e.x());return true;}return rowsHeld&&selected!=null&&selected.dragRows(e.x(),e.y());}
    void release(){captured=null;rowsHeld=false;if(selected!=null)selected.releaseRows();}
    boolean scroll(double x,double y,double amount){
        if(!panel.contains(x,y))return false;
        if(captured!=null||colorEdit||listening||!Double.isFinite(amount))return true;
        scroll=(int)Math.clamp(Math.round(scroll-amount*metrics.dp(31)),0,maxScroll);return true;
    }
    boolean key(KeyInput input){
        int k=input.key();if(k==GLFW.GLFW_KEY_F2||k==GLFW.GLFW_KEY_F11)return false;
        if(listening&&selected!=null){
            listening=false;if(k!=GLFW.GLFW_KEY_ESCAPE&&k!=GLFW.GLFW_KEY_RIGHT_SHIFT){
                module().bind.set(k==GLFW.GLFW_KEY_BACKSPACE||k==GLFW.GLFW_KEY_DELETE?GLFW.GLFW_KEY_UNKNOWN:k);
                if(VantuzClient.CONFIG!=null)VantuzClient.CONFIG.save();
            }return true;
        }
        if(colorEdit){
            if(k==GLFW.GLFW_KEY_ESCAPE)colorEdit=false;
            else if(k==GLFW.GLFW_KEY_ENTER||k==GLFW.GLFW_KEY_KP_ENTER){
                if(hex.matches("[a-fA-F0-9]{6}")){var store=CrosshairStore.get();store.setCurrent(store.current().withAll(Map.of("color","#"+hex.toLowerCase(Locale.ROOT),"mode",0)));colorEdit=false;}
            }else if(k==GLFW.GLFW_KEY_BACKSPACE||k==GLFW.GLFW_KEY_DELETE){hex=colorReplace||hex.isEmpty()?"":hex.substring(0,hex.length()-1);colorReplace=false;}
            else if(k==GLFW.GLFW_KEY_V&&(input.modifiers()&GLFW.GLFW_MOD_CONTROL)!=0){
                String v=MinecraftClient.getInstance().keyboard.getClipboard();
                if(v!=null&&v.matches("#?[0-9a-fA-F]{6}")){hex=v.replace("#","");colorReplace=false;}
            }else if(k==GLFW.GLFW_KEY_A&&(input.modifiers()&GLFW.GLFW_MOD_CONTROL)!=0)colorReplace=true;
            return true;
        }
        return selected!=null && !(module() instanceof Crosshair) && selected.keyPressed(input);
    }
    boolean chars(CharInput input){
        if(listening)return true;
        if(colorEdit){String s=input.asString().toLowerCase(Locale.ROOT);if(s.length()==1 && "0123456789abcdef".indexOf(s.charAt(0))>=0){if(colorReplace)hex="";if(hex.length()<6)hex+=s;colorReplace=false;}return true;}
        return selected!=null&&!(module() instanceof Crosshair)&&selected.charTyped(input);
    }
    SettingHints.Hint hintAt(double x,double y){
        if(!panel.contains(x,y)||listening||colorEdit||captured!=null)return null;
        for(int i=hits.size()-1;i>=0;i--){var h=hits.get(i);if(h.rect().contains(x,y))return new SettingHints.Hint(module()==null?"Сводка":module().name,h.hint());}
        return selected!=null && !(module() instanceof Crosshair) && body.contains(x,y)?selected.hintAt(x,y):null;
    }
}
