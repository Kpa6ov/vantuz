package com.he.vantuz.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.*;
import org.joml.Matrix3x2f;

/** Native extraction records, not screenshots: no game instance, UI input, profile, or tracker. */
public final class HudMagnifierCheck {
    private static int checked;
    private static void check(boolean yes) {
        checked++;
        if (!yes) throw new AssertionError("case " + checked);
    }
    private static final class Destination extends GuiRenderState {
        final List<GuiElementRenderState> output = new ArrayList<>();
        @Override public void addSimpleElement(SimpleGuiElementRenderState q) { output.add(q); }
        @Override public void addText(TextGuiElementRenderState t) { output.add(t); }
    }

    public static void main(String[] args) {
        var nativePose = new Matrix3x2f().translate(4,8);
        var clip = new ScreenRect(7,9,13,5);
        var colored = new ColoredQuadGuiElementRenderState(null,null,nativePose,1,1,20,7,-1,0xBB113355,clip);
        var textured = new TexturedQuadGuiElementRenderState(null,null,nativePose,4,3,7,9,.2f,.7f,.1f,.8f,-1,clip);
        var tiled = new TiledTexturedQuadGuiElementRenderState(null,null,nativePose,8,8,1,2,23,14,0,.7f,0,.8f,-1,null);
        var text = new TextGuiElementRenderState(null,null,nativePose,20,15,0xFF226688,0,true,false,clip);
        var frame = new HudPreviewFrame();
        check(frame.empty());
        frame.addSimpleElement(colored); frame.addText(text); frame.addSimpleElement(textured); frame.addSimpleElement(tiled);
        check(!frame.empty() && frame.supported());
        Random rng = new Random(28);
        for (int i=0;i<512;i++) {
            int dx=rng.nextInt(501)-250, dy=rng.nextInt(401)-200;
            float k=(25+rng.nextInt(776))/100f;
            var t=new Matrix3x2f().translate(dx,dy).scale(k);
            var view=new ScreenRect(dx+9,dy+9,rng.nextInt(180)+1,rng.nextInt(120)+1);
            var out=new Destination();
            frame.submit(out,view,t);
            check(out.output.size()==4);
            var a=(ColoredQuadGuiElementRenderState)out.output.get(0);
            var b=(TextGuiElementRenderState)out.output.get(1);
            var c=(TexturedQuadGuiElementRenderState)out.output.get(2);
            var d=(TiledTexturedQuadGuiElementRenderState)out.output.get(3);
            var expected=clip.transformEachVertex(t).intersection(view);
            var clipped=expected==null?ScreenRect.empty():expected;
            check(a.scissorArea().equals(clipped) && b.clipBounds.equals(clipped) && c.scissorArea().equals(clipped));
            check(d.scissorArea().equals(view));
            check(a.pose().m00()==k && Math.abs(a.pose().m20()-(dx+4*k))<.0001f);
            check(b.shadow && b.color==text.color && b.x==text.x && b.y==text.y);
            check(c.u1()==textured.u1() && c.v2()==textured.v2() && c.x2()==textured.x2());
            check(a.col2()==colored.col2() && d.tileWidth()==8);
            check(nativePose.m20()==4 && nativePose.m21()==8 && nativePose.m00()==1);
            int sw=rng.nextInt(900)+1,sh=rng.nextInt(300)+1,dw=rng.nextInt(700)+1,dh=rng.nextInt(320)+1;
            float fit=HudMagnifier.fit(sw,sh,dw,dh,1);
            check(sw*fit<=dw+.001f && sh*fit<=dh+.001f);
            check(Math.abs(sw*fit-dw)<.001f || Math.abs(sh*fit-dh)<.001f);
        }
        check(HudPreviewFrame.clip(null,new Matrix3x2f(),null)==null);
        check(HudMagnifier.fit(20,10,40,20,Float.NaN)==2f);
        check(HudMagnifier.fit(0,10,40,20,1f)==1f);
        HudMagnifier.clear();
        check(!HudMagnifier.watches(null));
        check(!HudMagnifier.isSample(null) && !HudMagnifier.status(null).isBlank());
        System.out.println("HudMagnifierCheck PASS: "+checked+" assertions, 512 deterministic transforms; no game launched");
    }
}
