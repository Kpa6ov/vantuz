package com.he.vantuz.gui;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.util.Lang;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.util.Identifier;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.he.vantuz.gui.LiquidCatalogLayout.Box;
import static com.he.vantuz.gui.LiquidCatalogLayout.Parts;

/** Native left rail and catalog. Only the shell owns inspector selection and persistent favorites. */
final class LiquidCatalog {
    interface Host {
        List<Module> modules();
        Category category();
        void categoryChanged(Category category);
        Set<String> favorites();
        void star(Module module);
        Module selected();
        void select(Module module,boolean pin);
        String account();
        void openChat();
        void openTheme();
    }
    private enum Group { CATEGORY, FAVORITES, RECENT }
    private record Action(Box region,Runnable run) {}
    private record Visible(Module module,Box clip,Parts parts) {}
    private final List<Action> actions=new ArrayList<>();
    private final List<Visible> rows=new ArrayList<>();
    private final List<Module> recent=new ArrayList<>();
    private final Map<Module,LiquidControls.Motion> switches=new IdentityHashMap<>();
    private static final Identifier MARKS=Identifier.of(VantuzClient.MOD_ID,"textures/gui/catalog_marks.png");
    private record RowLabel(String full,String visible,int width,float scale,int density) {}
    private final Map<Module,RowLabel> labels=new IdentityHashMap<>();
    private List<Module> results=List.of();
    private Group group=Group.CATEGORY;
    private Host host;
    private LiquidCatalogLayout l;
    private String query="";
    private boolean collapsed,activeOnly,searchFocus,slashPending;
    private Module bindTarget,keyboardRow;
    private boolean keyboardNav;
    private int scroll,maxScroll;
    private float scrollAt,markerAt;
    private boolean markerSet;
    private long tick;
    private float smooth;
    private boolean validHits;
    private String hoveredHint="", tipKey="";
    private long tipSince;
    boolean collapsed(){return collapsed;}
    List<Module> recent(){return List.copyOf(recent);}
    String query(){return query;}
    void cancelInput(){searchFocus=false;slashPending=false;bindTarget=null;keyboardNav=false;keyboardRow=null;}
    void clearHits(){actions.clear();rows.clear();validHits=false;}
    private void changed(){clearHits();keyboardRow=null;keyboardNav=false;scroll=0;scrollAt=0;}
    private void mark(Module m){recent.remove(m);recent.addFirst(m);if(recent.size()>8)recent.removeLast();}
    private RowLabel label(Module mod,TextRenderer tr,int width,int density){
        RowLabel old=labels.get(mod);float scale=UiFont.scale();
        if(old!=null&&old.width()==width&&old.scale()==scale&&old.density()==density)return old;
        String hint=Lang.hint(mod.name),full=hint==null||hint.isBlank()?mod.description:hint;
        RowLabel next=new RowLabel(full,UiFont.NAME.trim(tr,full,width),width,scale,density);
        labels.put(mod,next);return next;
    }
    private static String fold(String s){return s==null?"":s.strip().toLowerCase(Locale.ROOT);}
    private static boolean contains(String s,String needle){return s!=null&&s.toLowerCase(Locale.ROOT).contains(needle);}
    private static String glyph(Category c){
        return switch(c){case COMBAT->"\uE32A";case MOVEMENT->"\uE9E4";case RENDER->"\uE8F4";case WORLD->"\uE80B";case MISC->"\uE429";case MULTIACC->"\uE7FD";default->"\uE8EF";};
    }
    private static String moduleGlyph(Module m){
        return switch(m.name){
            case "Crosshair"->"\uE3B4";case "Fullbright"->"\uE430";case "Notifications"->"\uE7F4";case "MediaPlayer"->"\uE405";
            case "Nametags"->"\uE54E";case "ClientChat"->"\uE0B7";default->glyph(m.category);
        };
    }
    private void drawModuleMark(DrawContext c,TextRenderer tr,Module mod,Box tile,int color,int density) {
        int slot=LiquidCatalogLayout.markSlot(mod.name);
        if(slot<0){centered(UiFont.CROSS_ICON,c,tr,moduleGlyph(mod),tile,color);return;}
        int size=Math.max(1,l.dp(19)),physical=size*density;
        // Pre-filtered white path masks at 1x, 2x and 4x; color is live, not baked in.
        int region=physical<=27?19:physical<=54?38:76, v=region-19;
        c.drawTexture(RenderPipelines.GUI_TEXTURED,MARKS,tile.cx()-size/2,tile.cy()-size/2,
                slot*region,v,size,size,region,region,380,133,color);
    }
    private void choose(Group group,Category cat){
        this.group=group;query="";activeOnly=false;cancelInput();changed();host.categoryChanged(cat);Theme.uiSound();
    }
    void render(DrawContext c,TextRenderer tr,GuiMetrics m,int wx,int wy,int ww,int wh,int mx,int my,Host host){
        this.host=host;
        l=new LiquidCatalogLayout(m.u,wx,wy,wh,collapsed);
        int ms=LiquidAppearance.snapshot().animationMs();
        long now=System.nanoTime();double dt=tick==0?0.05:Math.max(0,Math.min(.10,(now-tick)*1e-9));tick=now;
        smooth=ms==0?1f:(float)(1.-Math.exp(-dt*6500./ms));
        validHits=true;actions.clear();rows.clear();hoveredHint="";
        List<Module> all=host.modules();
        if(bindTarget!=null&&!all.contains(bindTarget))bindTarget=null;
        recent.removeIf(mod->!all.contains(mod));
        Category category=host.category();
        Map<Category,Integer> counts=new EnumMap<>(Category.class);
        int stars=0;for(Module module:all){counts.merge(module.category,1,Integer::sum);if(host.favorites().contains(module.name))stars++;}
        drawSide(c,tr,m,mx,my,category,counts,stars);
        c.fill(l.list.right()-1,l.list.y(),l.list.right(),l.list.bottom(),0x29FFFFFF);
        String needle=fold(query);
        List<Module> view=new ArrayList<>();
        int countOn=0;
        List<Module> source=needle.isEmpty()&&group==Group.RECENT?recent:all;
        for(Module module:source){
            if(needle.isEmpty()){
                if(group==Group.CATEGORY&&module.category!=category)continue;
                if(group==Group.FAVORITES&&!host.favorites().contains(module.name))continue;
            }else if(!contains(module.name,needle)&&!contains(Lang.hint(module.name),needle)&&!contains(module.description,needle)&&!contains(module.category.label,needle))continue;
            boolean enabled=module.isEnabled();if(enabled)countOn++;
            if(!activeOnly||enabled)view.add(module);
        }
        results=view;
        String groupName=!needle.isEmpty()?"Поиск":switch(group){case CATEGORY->category.label;case FAVORITES->"Избранное";case RECENT->"Недавние";};
        Box heading=l.box(l.rail+22,90,528,120);
        String title=UiFont.CENTER_20.trim(tr,groupName,Math.max(0,heading.w()-l.dp(46)));
        text(UiFont.CENTER_20,c,tr,title,heading.x(),heading.cy(),Theme.TEXT);
        String count=Integer.toString(view.size());
        int countX=heading.x()+UiFont.CENTER_20.width(tr,title)+l.dp(10), countW=UiFont.TAB.width(tr,count)+l.dp(14);
        Box bCount=new Box(countX,heading.cy()-l.dp(20)/2,countW,l.dp(20));
        fill(c,bCount,7,0x1AD3DFFF); centered(UiFont.TAB,c,tr,count,bCount,LiquidControls.DIM);
        drawButton(c,tr,l.active,"Активные · "+countOn,activeOnly,mx,my);
        actions.add(new Action(l.active,()->{activeOnly=!activeOnly;cancelInput();changed();Theme.uiSound();}));
        drawSearch(c,tr,mx,my);
        maxScroll=l.maxScroll(view.size());scroll=Math.max(0,Math.min(maxScroll,scroll));
        scrollAt=Math.max(0,Math.min(maxScroll,scrollAt));scrollAt+=(scroll-scrollAt)*smooth;
        if(Math.abs(scroll-scrollAt)<.5)scrollAt=scroll;
        int px=Math.round(scrollAt);
        c.enableScissor(l.items.x(),l.items.y(),l.items.right(),l.items.bottom());
        try {
            for(int i=0;i<view.size();i++){
                Box row=l.row(i,px),clip=row.clip(l.items);if(clip.h()==0||clip.w()==0)continue;
                Module mod=view.get(i);
                String key=bindTarget==mod?"…":mod.bind.isBound()?mod.bind.displayValue():"—";
                Parts parts=l.parts(row,UiFont.SMALL.width(tr,key)+l.dp(12));
                rows.add(new Visible(mod,clip,parts));
                drawRow(c,tr,row,parts,mod,key,clip.has(mx,my),mx,my,ms);
            }
            if(view.isEmpty()){
                Box center=l.box(l.rail+14,232,645,289);
                centered(UiFont.CENTER_16,c,tr,"Ничего не найдено",center,Theme.TEXT);
                centered(UiFont.TAB,c,tr,group==Group.FAVORITES&&needle.isEmpty()?"Добавляй модули в избранное звездой":group==Group.RECENT&&needle.isEmpty()?"Здесь появятся недавно открытые модули":"Измени запрос или фильтр",l.box(l.rail+14,290,645,305),LiquidControls.DIM);
            }
        }finally{c.disableScissor();}
    }
    private void drawSide(DrawContext c,TextRenderer tr,GuiMetrics m,int mx,int my,Category category,Map<Category,Integer> counts,int stars){
        Box side=l.sidebar;c.fill(side.x()+1,side.y(),side.right(),side.bottom()-l.dp(15),0x12081528);
        c.fill(side.right()-1,side.y(),side.right(),side.bottom(),0x29FFFFFF);
        if(!collapsed)text(UiFont.SMALL_BOLD,c,tr,"КАТЕГОРИИ",l.x+l.dp(26),l.y+l.dp(100),LiquidControls.DIM);
        centered(UiFont.CROSS_ICON,c,tr,collapsed?"\uE315":"\uE314",l.fold,l.fold.has(mx,my)?Theme.TEXT:LiquidControls.DIM);
        actions.add(new Action(l.fold,()->{collapsed=!collapsed;cancelInput();clearHits();Theme.uiSound();}));
        int n=(int)counts.keySet().stream().filter(k->counts.get(k)>0).count();
        double rowH=Math.min(36,(430.-116.-18.-2*(n+1))/(n+2));
        double y=116;
        List<Box> boxes=new ArrayList<>();List<String> labels=new ArrayList<>(),icons=new ArrayList<>();
        List<Integer> nums=new ArrayList<>();Box selected=null;
        for(Category cat:Category.values()){
            if(!counts.containsKey(cat))continue;
            Box b=l.box(14,y,l.rail-12,y+rowH);
            boxes.add(b);labels.add(cat.label);icons.add(glyph(cat));nums.add(counts.get(cat));
            if(group==Group.CATEGORY&&category==cat&&fold(query).isEmpty())selected=b;
            actions.add(new Action(b,()->choose(Group.CATEGORY,cat)));
            y+=rowH+2;
        }
        Box line=l.box(22,y+7,l.rail-21,y+8);c.fill(line.x(),line.y(),line.right(),Math.max(line.y()+1,line.bottom()),0x27FFFFFF);
        y+=17;
        for(Group g:List.of(Group.FAVORITES,Group.RECENT)){
            Box b=l.box(14,y,l.rail-12,y+rowH);boolean fav=g==Group.FAVORITES;
            boxes.add(b);labels.add(fav?"Избранное":"Недавние");icons.add(fav?"\uE83A":"\uE8B5");nums.add(fav?stars:recent.size());
            if(group==g&&fold(query).isEmpty())selected=b;
            actions.add(new Action(b,()->choose(g,category)));y+=rowH+2;
        }
        if(selected!=null){
            float target=selected.y()-l.y;
            markerAt=markerSet?markerAt+(target-markerAt)*smooth:target;markerSet=true;
            Box marker=new Box(selected.x(),l.y+Math.round(markerAt),selected.w(),selected.h());
            fill(c,marker,13,Theme.alpha(Theme.ACCENT,35));border(c,marker,13,Theme.alpha(Theme.ACCENT,82));
        }
        for(int i=0;i<boxes.size();i++)drawNav(c,tr,boxes.get(i),labels.get(i),icons.get(i),nums.get(i),boxes.get(i)==selected,mx,my);
        Box chat=l.box(14,446,l.rail-12,482),theme=l.box(14,483,l.rail-12,519),profile=l.box(14,525,l.rail-12,585);
        drawNav(c,tr,chat,"ClientChat","\uE0B7",-1,false,mx,my);
        drawNav(c,tr,theme,"Оформление","\uE3AE",-1,false,mx,my);
        actions.add(new Action(chat,()->{cancelInput();clearHits();host.openChat();}));
        actions.add(new Action(theme,()->{cancelInput();clearHits();host.openTheme();}));
        c.fill(profile.x()+1,profile.y(),profile.right()-1,profile.y()+1,0x2EFFFFFF);
        if(profile.has(mx,my))fill(c,profile,10,0x12FFFFFF);
        int avatar=l.dp(32),ax=collapsed?profile.cx()-avatar/2:profile.x()+l.dp(9),ay=profile.cy()-avatar/2+l.dp(2);
        MinecraftClient client=MinecraftClient.getInstance();
        if(client.player!=null)PlayerSkinDrawer.draw(c,client.player.getSkin(),ax,ay,avatar);
        else {Box face=new Box(ax,ay,avatar,avatar);fill(c,face,8,Theme.alpha(Theme.ACCENT,36));centered(UiFont.CROSS_ICON,c,tr,"\uE7FD",face,Theme.TEXT);}
        if(!collapsed){
            int tx=ax+avatar+l.dp(10),tw=Math.max(0,profile.right()-tx-l.dp(13));
            text(UiFont.CENTER_13_BOLD,c,tr,UiFont.CENTER_13_BOLD.trim(tr,host.account(),tw),tx,profile.cy()-l.dp(5),Theme.TEXT);
            text(UiFont.TAB,c,tr,client.player!=null?"● В игре":"● Вне мира",tx,profile.cy()+l.dp(11),client.player!=null?Theme.ACCENT:LiquidControls.DIM);
        }
        actions.add(new Action(profile,()->{cancelInput();host.select(null,false);}));
    }
    private void drawNav(DrawContext c,TextRenderer tr,Box b,String name,String glyph,int num,boolean selected,int mx,int my){
        if(collapsed&&b.has(mx,my))hoveredHint=name+(num>=0?" · "+num:"");
        if(!selected&&b.has(mx,my))fill(c,b,13,0x15FFFFFF);
        int col=selected?Theme.ACCENT:Theme.TEXT,ix=collapsed?b.cx():b.x()+l.dp(20);
        UiFont.CROSS_ICON.drawCenteredY(c,tr,glyph,ix,b.cy(),col);
        if(!collapsed){
            int right=b.right()-l.dp(12),left=ix+l.dp(20),max=right-left-(num>=0?l.dp(22):0);
            UiFont font=selected?UiFont.CENTER_13_BOLD:UiFont.CENTER_13;
            String visible=font.trim(tr,name,Math.max(0,max));
            text(font,c,tr,visible,left,b.cy(),col);
            if(b.has(mx,my)&&!visible.equals(name))hoveredHint=name;
            if(num>=0)UiFont.TAB.drawRightBaseline(c,tr,Integer.toString(num),right,UiFont.TAB.baselineInBox(b.y(),b.h()),selected?Theme.ACCENT:LiquidControls.DIM);
        }
    }
    private void drawSearch(DrawContext c,TextRenderer tr,int mx,int my){
        Box b=l.search;fill(c,b,12,0x40071022);border(c,b,12,searchFocus?Theme.ACCENT:0x28EEF5FF);
        UiFont.CROSS_ICON.drawCenteredY(c,tr,"\uE8B6",b.x()+l.dp(19),b.cy(),LiquidControls.DIM);
        int tx=b.x()+l.dp(37),tw=Math.max(0,b.w()-l.dp(73));String s=query.isEmpty()?"Поиск модулей":query;
        s=searchFocus?UiFont.CENTER_12.tail(tr,s,tw):UiFont.CENTER_12.trim(tr,s,tw);
        text(UiFont.CENTER_12,c,tr,s,tx,b.cy(),query.isEmpty()?LiquidControls.DIM:Theme.TEXT);
        if(searchFocus&&(System.currentTimeMillis()/500)%2==0){
            int cx=tx+(query.isEmpty()?0:UiFont.CENTER_12.width(tr,s));c.fill(cx,b.cy()-l.dp(7),cx+1,b.cy()+l.dp(7),Theme.ACCENT);
        }
        Box hint=new Box(b.right()-l.dp(26),b.cy()-l.dp(10),l.dp(17),l.dp(20));fill(c,hint,5,0x20FFFFFF);centered(UiFont.TAB,c,tr,"/",hint,LiquidControls.DIM);
        actions.add(new Action(b,()->{cancelInput();searchFocus=true;}));
    }
    private void drawButton(DrawContext c,TextRenderer tr,Box b,String s,boolean on,int mx,int my){
        fill(c,b,15,on?Theme.alpha(Theme.ACCENT,36):b.has(mx,my)?0x23FFFFFF:0x0DFFFFFF);
        border(c,b,15,on?Theme.alpha(Theme.ACCENT,82):0x28FFFFFF);
        centered(UiFont.TAB,c,tr,s,b,on?Theme.ACCENT:Theme.TEXT);
    }
    private void drawRow(DrawContext c,TextRenderer tr,Box b,Parts p,Module mod,String key,boolean hover,int mx,int my,int ms){
        boolean chosen=host.selected()==mod,focused=keyboardNav&&keyboardRow==mod;
        if(chosen||hover||focused){
            fill(c,b,15,chosen?Theme.alpha(Theme.ACCENT,31):0x14FFFFFF);
            if(chosen)Theme.gradient(c,b.x()+1,b.y()+1,b.w()-2,b.h()-2,l.dp(14),Theme.ACCENT,23,0,true);
            border(c,b,15,chosen||focused?Theme.alpha(Theme.ACCENT,85):0x25FFFFFF);
        }
        boolean showBind=mod.bind.isBound()||bindTarget==mod||hover||focused;
        int density=MinecraftClient.getInstance().getWindow().getScaleFactor();
        fill(c,p.icon(),11,chosen?Theme.alpha(Theme.ACCENT,28):0x0EE2EDFF);
        border(c,p.icon(),11,0x1AFFFFFF);
        drawModuleMark(c,tr,mod,p.icon(),chosen?Theme.ACCENT:Theme.TEXT,density);
        int tx=p.text().x(),tw=p.labelWidth(showBind,l.dp(9));
        String name=UiFont.CENTER_13_BOLD.trim(tr,mod.name,tw);
        RowLabel label=label(mod,tr,tw,density);
        text(UiFont.CENTER_13_BOLD,c,tr,name,tx,b.cy()-l.dp(8),chosen?Theme.ACCENT:Theme.TEXT);
        text(UiFont.NAME,c,tr,label.visible(),tx,b.cy()+l.dp(9),LiquidControls.DIM);
        if(hover&&p.at(mx,my)==LiquidCatalogLayout.Target.ROW){
            if(!name.equals(mod.name))hoveredHint=mod.name+" · "+label.full();
            else if(!label.visible().equals(label.full()))hoveredHint=label.full();
        }
        if(hover && p.bind().has(mx,my))hoveredHint=bindTarget==mod?"Нажми клавишу. Esc — отмена, Delete — убрать":"Назначить клавишу";
        if(hover && p.star().has(mx,my))hoveredHint=host.favorites().contains(mod.name)?"Убрать из избранного":"В избранное";
        if(showBind){
            fill(c,p.bind(),5,bindTarget==mod?Theme.alpha(Theme.ACCENT,40):0x160A1122);
            border(c,p.bind(),5,bindTarget==mod?Theme.ACCENT:0x29FFFFFF);
            centered(UiFont.SMALL,c,tr,UiFont.SMALL.trim(tr,key,Math.max(0,p.bind().w()-l.dp(6))),p.bind(),LiquidControls.DIM);
        }
        boolean fav=host.favorites().contains(mod.name);
        centered(UiFont.CROSS_ICON,c,tr,fav?"\uE838":"\uE83A",p.star(),fav||p.star().has(mx,my)?Theme.ACCENT:LiquidControls.DIM);
        LiquidControls.Motion animation=switches.computeIfAbsent(mod,unused->new LiquidControls.Motion(mod.isEnabled()));
        float v=animation.at(mod.isEnabled(),System.nanoTime(),ms);Box t=p.toggle();
        LiquidControls.toggle(c,t.x(),t.y(),t.w(),t.h(),v,t.has(mx,my),false,true);
    }
    /** Called after the inspector so the glyphs are never clipped by a neighboring column. */
    void drawTooltip(DrawContext c,TextRenderer tr,int mouseX,int mouseY) {
        if(l==null||!validHits)return;
        long now=System.nanoTime();
        if(!hoveredHint.equals(tipKey)){tipKey=hoveredHint;tipSince=now;}
        if(tipKey.isEmpty()||now-tipSince<430_000_000L||bindTarget!=null)return;
        int pad=l.dp(9),max=Math.max(1,l.dp(285));
        List<String> lines=LiquidCatalogLayout.wrapHint(tipKey,max,s->UiFont.CENTER_12.width(tr,s));
        int widest=0;for(String line:lines)widest=Math.max(widest,UiFont.CENTER_12.width(tr,line));
        int lh=Math.max(1,Math.round(UiFont.CENTER_12.lineHeight())),w=widest+2*pad,h=lines.size()*lh+2*pad;
        int x=Math.max(l.x+l.dp(3),Math.min(mouseX+l.dp(12),l.x+l.dp(977)-w));
        int y=mouseY+l.dp(14);if(y+h>l.list.bottom()-l.dp(4))y=Math.max(l.y+l.dp(3),mouseY-l.dp(8)-h);
        LiquidSurface.drawCompact(c,x,y,w,h,l.dp(9),1f);
        int cy=y+pad+lh/2;
        for(String value:lines){text(UiFont.CENTER_12,c,tr,value,x+pad,cy,Theme.TEXT);cy+=lh;}
    }
    private static void text(UiFont f,DrawContext c,TextRenderer tr,String s,int x,int cy,int color){
        f.drawBaseline(c,tr,s,x,cy+f.capHeight()/2f,color);
    }
    private static void centered(UiFont f,DrawContext c,TextRenderer tr,String s,Box b,int color){f.drawCenteredY(c,tr,s,b.cx(),b.cy(),color);}
    private void fill(DrawContext c,Box b,int r,int col){Theme.rounded(c,b.x(),b.y(),b.w(),b.h(),l.dp(r),col);}
    private void border(DrawContext c,Box b,int r,int col){Theme.hairline(c,b.x(),b.y(),b.w(),b.h(),l.dp(r),1,col);}
    boolean click(double mx,double my,int button){
        if(l==null||host==null)return false;
        if(!l.sidebar.has(mx,my)&&!l.list.has(mx,my)){cancelInput();return false;}
        if(!validHits)return true;
        if(button==GLFW.GLFW_MOUSE_BUTTON_LEFT){
            for(Action action:actions)if(action.region.has(mx,my)){action.run.run();return true;}
        }
        cancelInput();
        for(Visible row:rows)if(row.clip.has(mx,my)){
            Module mod=row.module;var part=row.parts.at(mx,my);
            if(button==GLFW.GLFW_MOUSE_BUTTON_LEFT)switch(part){
                case STAR -> {host.star(mod);clearHits();}
                case SWITCH -> {mod.toggle();mark(mod);clearHits();Theme.uiSound();}
                case BIND -> bindTarget=mod;
                case ROW -> {select(mod,false);}
            }else if(button==GLFW.GLFW_MOUSE_BUTTON_RIGHT&&part==LiquidCatalogLayout.Target.ROW)select(mod,true);
            return true;
        }
        return true;
    }
    private void select(Module module,boolean pin){
        boolean close=host.selected()==module&&!pin;
        if(!close)mark(module);
        host.select(close?null:module,pin);
        clearHits();Theme.uiSound();
    }
    boolean scroll(double x,double y,double amount){
        if(l==null||!l.items.has(x,y)||!Double.isFinite(amount))return false;
        if(amount!=0)scroll=(int)Math.round(Math.max(0,Math.min(maxScroll,scroll-amount*l.dp(42))));
        return true;
    }
    boolean keyPressed(KeyInput input){
        if(host==null)return false;
        int k=input.key();slashPending=false;
        if(bindTarget!=null){
            Module mod=bindTarget;bindTarget=null;
            if(k!=GLFW.GLFW_KEY_ESCAPE&&k!=GLFW.GLFW_KEY_RIGHT_SHIFT&&k>0){
                mod.bind.set(k==GLFW.GLFW_KEY_BACKSPACE||k==GLFW.GLFW_KEY_DELETE?GLFW.GLFW_KEY_UNKNOWN:k);
                mark(mod);Theme.uiSound();
            }
            clearHits();return true;
        }
        if(searchFocus){
            if(k==GLFW.GLFW_KEY_ESCAPE){searchFocus=false;keyboardNav=false;return true;}
            if(k==GLFW.GLFW_KEY_ENTER||k==GLFW.GLFW_KEY_KP_ENTER){searchFocus=false;if(keyboardNav&&keyboardRow!=null)select(keyboardRow,false);return true;}
            if(k==GLFW.GLFW_KEY_UP||k==GLFW.GLFW_KEY_DOWN){move(k==GLFW.GLFW_KEY_UP?-1:1);return true;}
            if(k==GLFW.GLFW_KEY_BACKSPACE&&!query.isEmpty()){query=query.substring(0,query.offsetByCodePoints(query.length(),-1));changed();}
            if(k==GLFW.GLFW_KEY_V&&(input.modifiers()&GLFW.GLFW_MOD_CONTROL)!=0)append(MinecraftClient.getInstance().keyboard.getClipboard());
            return true;
        }
        if(k==GLFW.GLFW_KEY_SLASH){searchFocus=true;slashPending=true;return true;}
        if(k==GLFW.GLFW_KEY_DOWN||k==GLFW.GLFW_KEY_UP){move(k==GLFW.GLFW_KEY_UP?-1:1);return true;}
        if(keyboardNav&&keyboardRow!=null&&(k==GLFW.GLFW_KEY_ENTER||k==GLFW.GLFW_KEY_KP_ENTER)){select(keyboardRow,false);return true;}
        if(keyboardNav&&k==GLFW.GLFW_KEY_ESCAPE){keyboardNav=false;keyboardRow=null;return true;}
        return false;
    }
    private void move(int direction){
        if(results.isEmpty()||!validHits)return;
        int at=keyboardRow==null?-1:results.indexOf(keyboardRow),index=at<0?(direction>0?0:results.size()-1):Math.max(0,Math.min(results.size()-1,at+direction));
        keyboardNav=true;keyboardRow=results.get(index);
        Box r=l.row(index,scroll);if(r.y()<l.items.y())scroll+=r.y()-l.items.y();else if(r.bottom()>l.items.bottom())scroll+=r.bottom()-l.items.bottom();
        scroll=Math.max(0,Math.min(scroll,maxScroll));
    }
    boolean charTyped(CharInput input){
        if(bindTarget!=null)return true;
        if(!searchFocus)return false;
        String s=input.asString();
        if(slashPending&&"/".equals(s)){slashPending=false;return true;}
        slashPending=false;append(s);return true;
    }
    private void append(String s){
        if(s==null)return;
        StringBuilder builder=new StringBuilder(query);
        int room=96-query.codePointCount(0,query.length());
        s.codePoints().filter(cp->!Character.isISOControl(cp)).limit(Math.max(0,room)).forEach(builder::appendCodePoint);
        String next=builder.toString();if(!next.equals(query)){query=next;changed();}
    }
}
