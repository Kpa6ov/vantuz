package com.he.vantuz.gui;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.gui.crosshair.CrosshairStore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** The contents below the shared chrome. Draw and hit-test use identical rounded edges. */
public final class AppearancePane {
    private static final String[] MATERIALS={"Liquid","Frost","Graphite"};
    private static final LiquidAppearance.Material[] MODES=LiquidAppearance.Material.values();
    private static final String[] LABELS={"Размытие","Плотность фона","Скругление","Преломление и блики","Анимации"};
    private static final String[] SUFFIX={" px","%"," px","%"," мс"};
    private static final int[] MIN={0,20,6,0,0},MAX={48,100,36,100,350};
    private static final int[] COLORS={LiquidAppearance.INITIAL_ACCENT,0xff81cdff,0xffc6abff,0xffff9eae,0xffffd090};
    private static final String[] LIGHT={"Закат","День","Ночь"};
    // One small resource-managed atlas, never a captured world or a cached framebuffer.
    private static final Identifier LAKE = Identifier.of("vantuz", "textures/gui/appearance_lake.png");
    private static final int TILE_W = 512, TILE_H = 224;
    private static final int LIGHT_W = 480, LIGHT_H = 126;
    private static final int ATLAS_W = 3 * TILE_W, ATLAS_H = 3 * TILE_H + LIGHT_H;
    private static final int WHITE=0xfff4f7ff;
    private final Runnable back,configs,resetWindow;
    private final LiquidControls.Motion switchMotion=new LiquidControls.Motion(true);
    private int wx,wy,mouseX,mouseY,slider=-1,focus=-1,pressed=-1;
    private float scale=1;
    private boolean testToggle=true,hexOpen,replaceHex;
    private String hex="";
    private long toastAt=Long.MIN_VALUE;
    private String toast="";
    public AppearancePane(Runnable back,Runnable configs,Runnable resetWindow){
        this.back=back;this.configs=configs;this.resetWindow=resetWindow;
    }
    private int px(double n){return Math.round((float)n*scale);}
    private int x(double n){return wx+px(n);}
    private int y(double n){return wy+px(n);}
    private record Box(int x,int y,int w,int h){
        int right(){return x+w;}int bottom(){return y+h;}
        boolean has(double px,double py){return px>=x&&px<right()&&py>=y&&py<bottom();}
    }
    private Box box(double left,double top,double width,double height) {
        return new Box(x(left),y(top),x(left+width)-x(left),y(top+height)-y(top));
    }
    private Box control(int id) {
        if(id==0)return box(30,93,33,33);
        if(id==1)return box(812,95,137,30);
        if(id>=2&&id<=4)return box(50+(id-2)*92,202,92,34);
        if(id>=5&&id<=9)return box(49,252+(id-5)*53,279,45);
        if(id>=10&&id<=15)return box(386+(id-10)*30,196,29,30);
        if(id==16)return box(382,361,255,36);
        if(id==17)return box(382,407,255,38);
        if(id==18)return box(382,463,255,31);
        if(id==19)return box(691,444,240,31);
        if(id==20)return box(691,488,240,31);
        if(id>=21&&id<=23)return box(691,201+(id-21)*81,240,63);
        throw new IllegalArgumentException("Invalid control");
    }
    private void label(DrawContext c,TextRenderer tr,UiFont f,String text,double left,double base,double width,int ink){
        f.drawBaseline(c,tr,f.trim(tr,text,px(width)),x(left),y(base),ink);
    }
    private void panel(DrawContext c,Box b,int r,int fill,int line){
        Theme.rounded(c,b.x,b.y,b.w,b.h,px(r),fill);Theme.hairline(c,b.x,b.y,b.w,b.h,px(r),1,line);
    }
    private void button(DrawContext c,TextRenderer tr,int id,String text,boolean primary){
        Box b=control(id);LiquidControls.button(c,tr,b.x,b.y,b.w,b.h,px(12),text,primary,b.has(mouseX,mouseY),pressed==id,focus==id,true);
    }
    public void render(DrawContext c,TextRenderer tr,int wx,int wy,float scale,int mx,int my){
        this.wx=wx;this.wy=wy;this.scale=Math.max(.01f,scale);mouseX=mx;mouseY=my;
        UiFont.setScale(this.scale);
        Box backBox=control(0);
        UiFont.CROSS_ICON.drawCenteredY(c,tr,"\uE5C4",backBox.x+backBox.w/2,backBox.y+backBox.h/2,focus==0||backBox.has(mx,my)?Theme.ACCENT:LiquidControls.DIM);
        label(c,tr,UiFont.CROSS_TITLE,"Оформление",72,117,500,WHITE);
        button(c,tr,1,"Выровнять окно",false);
        panel(c,box(30,145,317,398),16,0x09000000,LiquidControls.LINE);
        panel(c,box(363,145,293,398),16,0x09000000,LiquidControls.LINE);
        panel(c,box(672,145,278,398),16,0x09000000,LiquidControls.LINE);
        label(c,tr,UiFont.CENTER_16,"Материал",49,178,278,WHITE);
        label(c,tr,UiFont.CENTER_16,"Цвет темы",382,178,255,WHITE);
        label(c,tr,UiFont.CENTER_16,"Освещение мира",691,178,240,WHITE);
        LiquidAppearance.Snapshot s=LiquidAppearance.snapshot();
        Box seg=box(49,202,279,35);Theme.rounded(c,seg.x,seg.y,seg.w,seg.h,px(13),0x31000000);
        for(int i=0;i<3;i++){
            Box b=control(2+i);boolean active=s.material()==MODES[i], hovered=b.has(mx,my);
            Box inner=new Box(b.x+px(3),b.y+px(3),b.w-2*px(3),b.h-2*px(3));
            if(active||hovered||focus==2+i)panel(c,inner,9,active?Theme.alpha(Theme.ACCENT,46):0x12ffffff,focus==2+i?Theme.ACCENT:Theme.alpha(Theme.ACCENT,85));
            UiFont.LIQUID_NAV.drawCenteredY(c,tr,MATERIALS[i],b.x+b.w/2,b.y+b.h/2,active?Theme.ACCENT:WHITE);
        }
        for(int i=0;i<5;i++){
            Box b=control(5+i);int v=value(s,i);int top=252+i*53;
            label(c,tr,UiFont.LIQUID_NAV,LABELS[i],49,top+16,195,WHITE);
            UiFont.CENTER_13_BOLD.drawRightBaseline(c,tr,v+SUFFIX[i],b.right(),y(top+16),Theme.ACCENT);
            LiquidControls.slider(c,b.x,y(top+30),b.w,Math.max(1,px(4)),(v-MIN[i])/(float)(MAX[i]-MIN[i]),focus==5+i||slider==i,true);
        }
        for(int i=0;i<6;i++){
            Box b=control(10+i);int cx=b.x+b.w/2,cy=b.y+b.h/2;boolean current=i<5 && Theme.ACCENT==COLORS[i];
            if(current||focus==10+i)Theme.hairline(c,cx-px(13),cy-px(13),2*px(13),2*px(13),px(13),1,current?WHITE:Theme.ACCENT);
            if(i<5)Theme.circle(c,cx,cy,px(9),COLORS[i]);
            else {
                // Compact colour-wheel button; the field accepts every 24-bit RGB value exactly.
                for(int j=0;j<6;j++){double a=Math.PI*j/3;Theme.circle(c,cx+(float)(Math.cos(a)*px(4)),cy+(float)(Math.sin(a)*px(4)),px(5),Theme.hsbToRgb(j/6f,.54f,1));}
            }
        }
        Box preview=box(381.5,238.25,255.08,112);
        int column=switch(s.material()){case LIQUID -> 0; case FROST -> 1; case GRAPHITE -> 2;};
        lake(c,preview,column*TILE_W,LiquidAppearance.light()*TILE_H,TILE_W,TILE_H,previewTint(Theme.ACCENT));
        var store=CrosshairStore.get();var params=store.current();
        CrosshairPreview.aim(c,new CrosshairEditorLayout.Box(preview.x,preview.y,preview.w,preview.h),1,params,params.integer("shape")==8?store.image(params):null,0,0);
        label(c,tr,UiFont.CENTER_13,"Переключатель",382,383,180,WHITE);
        Box sb=box(600,368,37,21);float phase=switchMotion.at(testToggle,System.nanoTime(),s.animationMs());
        LiquidControls.toggle(c,sb.x,sb.y,sb.w,sb.h,phase,control(16).has(mx,my),pressed==16,true);
        if(focus==16)Theme.hairline(c,sb.x-1,sb.y-1,sb.w+2,sb.h+2,sb.h/2,1,Theme.ACCENT);
        button(c,tr,17,"Проверить уведомление",true);button(c,tr,18,"Стили и конфиги",false);
        for(int i=0;i<3;i++){
            Box b=control(21+i);lake(c,b,i*TILE_W,3*TILE_H,LIGHT_W,LIGHT_H,0xffffffff);
            if(i==LiquidAppearance.light()||focus==21+i)Theme.hairline(c,b.x-px(3),b.y-px(3),b.w+2*px(3),b.h+2*px(3),px(14),2,Theme.ACCENT);
            label(c,tr,UiFont.CENTER_13_BOLD,LIGHT[i],705,237+81*i,200,WHITE);
        }
        button(c,tr,19,"Сбросить оформление",false);button(c,tr,20,"Палитра, масштаб и звуки…",false);
        if(hexOpen)hexPopup(c,tr);
        if(toastAt!=Long.MIN_VALUE && System.nanoTime()-toastAt<2_000_000_000L){
            Box b=box(295,550,390,36);panel(c,b,12,0xee101c2a,LiquidControls.LINE);
            UiFont.CENTER_13.drawCenteredY(c,tr,UiFont.CENTER_13.trim(tr,toast,b.w-px(20)),b.x+b.w/2,b.y+b.h/2,WHITE);
        }
    }
    private static int previewTint(int accent){
        // A light colour cast on the material sample, not the three illumination references.
        int r=229+(accent>>>16&255)*26/255, g=229+(accent>>>8&255)*26/255, b=229+(accent&255)*26/255;
        return 0xff000000|r<<16|g<<8|b;
    }
    private void lake(DrawContext c,Box b,int u,int v,int sourceW,int sourceH,int tint){
        if(b.w<=0||b.h<=0)return;
        c.drawTexture(RenderPipelines.GUI_TEXTURED,LAKE,b.x,b.y,u,v,b.w,b.h,sourceW,sourceH,ATLAS_W,ATLAS_H,tint);
        Theme.hairline(c,b.x,b.y,b.w,b.h,px(13),1,LiquidControls.LINE);
    }
    private void hexPopup(DrawContext c,TextRenderer tr){
        Box bg=box(346,180,288,118),field=box(365,214,245,34);
        panel(c,bg,12,0xf5162130,LiquidControls.LINE);label(c,tr,UiFont.CENTER_13_BOLD,"Свой цвет · HEX RGB",366,204,238,WHITE);
        panel(c,field,7,0xff101928,Theme.ACCENT);
        if(replaceHex){Box h=box(379,221,59,19);Theme.rounded(c,h.x,h.y,h.w,h.h,px(3),Theme.alpha(Theme.ACCENT,65));}
        label(c,tr,UiFont.CENTER_13,"#"+hex+"│",374,237,200,WHITE);
        Box ok=box(365,258,116,29),cancel=box(491,258,119,29);
        LiquidControls.button(c,tr,ok.x,ok.y,ok.w,ok.h,px(8),"Применить",true,ok.has(mouseX,mouseY),false,false,hex.length()==6);
        LiquidControls.button(c,tr,cancel.x,cancel.y,cancel.w,cancel.h,px(8),"Отмена",false,cancel.has(mouseX,mouseY),false,false,true);
    }
    private static int value(LiquidAppearance.Snapshot s,int row){return switch(row){case 0->s.blur();case 1->s.density();case 2->s.radius();case 3->s.refraction();case 4->s.animationMs();default->throw new IllegalArgumentException();};}
    private void notify(String text){toast=text;toastAt=System.nanoTime();}
    private void save(){if(VantuzClient.CONFIG!=null && !VantuzClient.CONFIG.saveAppearance())notify("Не удалось сохранить оформление");}
    public boolean modalOpen(){return hexOpen;}
    public boolean click(double xx,double yy,int button){
        if(button!=0)return hexOpen;
        if(hexOpen){
            if(box(365,258,116,29).has(xx,yy)){applyHex();return true;}
            if(box(491,258,119,29).has(xx,yy)||!box(346,180,288,118).has(xx,yy))hexOpen=false;
            return true;
        }
        for(int i=0;i<24;i++)if(control(i).has(xx,yy)){
            focus=pressed=i;
            if(i>=5 && i<=9){slider=i-5;drag(xx,yy);}else activate(i);
            return true;
        }
        focus=-1;return false;
    }
    private void activate(int id){
        if(id==0){cancelCapture();back.run();return;}
        if(id==1){cancelCapture();resetWindow.run();return;}
        if(id>=2&&id<=4){LiquidAppearance.set(LiquidAppearance.preset(MODES[id-2]));save();return;}
        if(id>=10&&id<=14){Theme.setAccent(COLORS[id-10]);save();return;}
        if(id==15){hexOpen=replaceHex=true;hex=String.format(java.util.Locale.ROOT,"%06X",Theme.ACCENT&0xffffff);return;}
        if(id==16){testToggle=!testToggle;return;}
        if(id==17){notify("Vantuz · Пример уведомления");return;}
        if(id==18){cancelCapture();configs.run();return;}
        if(id==19){LiquidAppearance.reset();Theme.setAccent(LiquidAppearance.INITIAL_ACCENT);notify("Оформление сброшено");save();resetWindow.run();return;}
        if(id==20){var mc=MinecraftClient.getInstance();cancelCapture();mc.setScreen(new ThemeScreen(mc.currentScreen));return;}
        if(id>=21&&id<=23){LiquidAppearance.setLight(id-21);save();}
    }
    public boolean drag(double xx,double yy){
        if(slider<0)return false;Box b=control(5+slider);
        float ratio=(float)Math.clamp((xx-b.x)/Math.max(1,b.w),0,1);
        LiquidAppearance.set(LiquidAppearance.snapshot().withRow(slider,Math.round(MIN[slider]+ratio*(MAX[slider]-MIN[slider]))));
        return true;
    }
    public boolean release(){boolean captured=pressed!=-1||slider!=-1;if(slider!=-1)save();pressed=slider=-1;return captured;}
    public void cancelCapture(){release();hexOpen=false;focus=-1;}
    public boolean key(int key){
        if(hexOpen){
            if(key==GLFW.GLFW_KEY_ESCAPE)hexOpen=false;
            else if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER)applyHex();
            else if(key==GLFW.GLFW_KEY_BACKSPACE||key==GLFW.GLFW_KEY_DELETE){hex=replaceHex||hex.isEmpty()?"":hex.substring(0,hex.length()-1);replaceHex=false;}
            return true;
        }
        if(key==GLFW.GLFW_KEY_TAB){focus=(focus+1)%24;return true;}
        if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER||key==GLFW.GLFW_KEY_SPACE){
            if(focus<0)return false;activate(focus);return true;
        }
        if(focus>=5 && focus<=9 && (key==GLFW.GLFW_KEY_LEFT||key==GLFW.GLFW_KEY_RIGHT||key==GLFW.GLFW_KEY_HOME||key==GLFW.GLFW_KEY_END)){
            int row=focus-5,v=switch(key){case GLFW.GLFW_KEY_HOME->MIN[row];case GLFW.GLFW_KEY_END->MAX[row];default->value(LiquidAppearance.snapshot(),row)+(key==GLFW.GLFW_KEY_RIGHT?1:-1);};
            LiquidAppearance.set(LiquidAppearance.snapshot().withRow(row,v));save();return true;
        }
        return false;
    }
    public boolean charTyped(int cp){
        if(!hexOpen)return false;
        if(cp>=0&&cp<128&&Character.digit(cp,16)>=0){
            if(replaceHex){hex="";replaceHex=false;}
            if(hex.length()<6)hex+=Character.toUpperCase((char)cp);
        }
        return true;
    }
    private void applyHex(){if(hex.length()!=6)return;Theme.setAccent(Integer.parseInt(hex,16));hexOpen=false;save();}
}
