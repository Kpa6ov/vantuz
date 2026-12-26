package com.he.vantuz.gui;

import com.he.vantuz.gui.CrosshairEditorLayout.Box;
import com.he.vantuz.gui.crosshair.CrosshairStore;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Untinted world preview. No camera, world, player input or module state is changed. */
final class LiquidCrosshairWorldPreview extends Screen {
    private final Screen parent;
    LiquidCrosshairWorldPreview(Screen parent) {
        super(Text.literal("Прицел на фоне мира")); this.parent=parent;
    }
    @Override public boolean shouldPause(){return false;}
    @Override public void close(){if(client!=null)client.setScreen(parent);}
    @Override public void render(DrawContext c,int mx,int my,float delta) {
        UiFont.setScale(1f);
        var store=CrosshairStore.get(); var snapshot=store.current();
        CrosshairPreview.aim(c,new Box(0,0,width,height),1,snapshot,store.image(snapshot),0,0);
        String label=client!=null && client.world!=null?"Прицел в игре · 1:1":"Мир не загружен · 1:1";
        int w=Math.min(width-8,UiFont.CENTER_12.width(textRenderer,label+"   ×")+24);
        if(w<=0)return;
        int x=(width-w)/2;
        Theme.rounded(c,x,8,w,26,10,0xdb161d29);
        UiFont.CENTER_12.drawCenteredY(c,textRenderer,UiFont.CENTER_12.trim(textRenderer,label+"   ×",w-8),width/2,21,0xfff3f5f6);
    }
    @Override public boolean mouseClicked(Click click,boolean doubled) {
        if(click.button()==0)close(); return true;
    }
}
