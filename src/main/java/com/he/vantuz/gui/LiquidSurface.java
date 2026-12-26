package com.he.vantuz.gui;

import com.he.vantuz.VantuzClient;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

/** One optical sheet; called after world rendering and before deferred GUI drawing (Yarn 1.21.11). */
public final class LiquidSurface {
    private LiquidSurface() {}
    private static final Identifier SHEET = Identifier.of("vantuz", "dynamic/liquid_surface");
    private static final Identifier COMPACT = Identifier.of("vantuz", "dynamic/liquid_compact");
    private static final Identifier EDITOR_CANVAS = Identifier.of("vantuz", "dynamic/hud_editor_canvas");
    private static final int UV_GRID = 1 << 20;
    private static final int UBO_BYTES = 96;
    private static final RenderPipeline X = pipeline("blur_x", true);
    private static final RenderPipeline Y = pipeline("blur_y", false);
    private static final RenderPipeline MIX = pipeline("sheet", false);
    private static final RenderPipeline SMALL = pipeline("compact", false);
    private static final RenderPipeline CANVAS = RenderPipeline.builder()
            .withLocation(Identifier.of("vantuz","pipeline/liquid/hud_editor_canvas"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(Identifier.of("vantuz","core/liquid/hud_editor_canvas"))
            .withUniform("Glass",UniformType.UNIFORM_BUFFER).withSampler("Scene")
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withCull(false)
            .withVertexFormat(VertexFormats.EMPTY,VertexFormat.DrawMode.TRIANGLES).build();
    private static final OptionalInt LOAD = OptionalInt.empty();
    private static Pool pool;
    private static long frame, lastUse = -3, lastCanvasUse = -3, captured, passes, composites, allocations;
    private static boolean freshWorld, failed, worldPreview, sceneReady, blurReady, canvasReady, compactReady, primaryUsed;
    private static ClientWorld worldIdentity;
    private static String diagnostic = "idle";

    private static RenderPipeline pipeline(String name, boolean horizontal) {
        boolean sheet = name.equals("sheet");
        RenderPipeline.Builder b = RenderPipeline.builder()
                .withLocation(Identifier.of("vantuz", "pipeline/liquid/" + name))
                .withVertexShader("core/screenquad")
                .withFragmentShader(Identifier.of("vantuz", "core/liquid/" + (sheet ? "sheet" : name.equals("compact") ? "compact" : "blur")))
                .withUniform("Glass", UniformType.UNIFORM_BUFFER).withSampler("Scene")
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withCull(false)
                .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES);
        if (horizontal) b.withShaderDefine("HORIZONTAL");
        if (sheet) b.withSampler("SoftScene");
        return b.build();
    }

    /** At GameRenderer.render HEAD. A render(false) must not sample last frame's composited GUI. */
    public static void beginFrame(boolean tick) {
        frame++;
        MinecraftClient client = MinecraftClient.getInstance();
        if (worldIdentity != client.world || (pool != null && frame - lastUse > 2)
                || (pool != null && failed)) release();
        // The global compact pool can stay live after closing the editor. Release only its
        // now-idle full-size canvas at a later frame boundary, never within deferred drawing.
        if (pool!=null && pool.canvas!=null && frame-lastCanvasUse>2) pool.releaseCanvas();
        worldIdentity = client.world;
        freshWorld = tick;
        sceneReady = blurReady = canvasReady = compactReady = primaryUsed = worldPreview = false;
        if(!failed)diagnostic="idle";
    }

    /** Called on the render thread after resource reload. ShaderLoader owns program recompilation. */
    public static void reload() { release(); failed = false; diagnostic = "reloaded"; }
    public static void release() {
        sceneReady = blurReady = canvasReady = compactReady = primaryUsed = worldPreview = false;
        if (pool != null) { pool.close(); pool = null; }
    }
    public static String diagnostic() { return diagnostic; }
    public static long framesCaptured() { return captured; }
    public static long blurPasses() { return passes; }
    public static long compositePasses() { return composites; }
    public static long allocations() { return allocations; }
    public static int liveTargets() { return pool == null ? 0 : pool.targets(); }
    public static long liveTextureBytes() { return pool == null ? 0 : pool.bytes(); }
    private static boolean flat(LiquidAppearance.Snapshot a) {
        return a.material() == LiquidAppearance.Material.GRAPHITE
                || (a.blur() == 0 && a.refraction() == 0 && a.highlights() == 0);
    }

    /** Set for the most recent draw only; callers paint a flat preview when unavailable. */
    public static boolean hasWorldPreview() { return worldPreview; }

    /** Logical GUI coordinates, contained within the sheet. No independent scene capture. */
    public record Preview(int x, int y, int width, int height, int radius) {
        private boolean inside(int x0, int y0, int w, int h) {
            return width > 0 && height > 0 && x >= x0 && y >= y0
                    && (long)x + width <= (long)x0 + w
                    && (long)y + height <= (long)y0 + h;
        }
    }

    /** x/y/w/h/radius in logical GUI px; scale is the design-to-GUI factor. The cursor is GUI-local. */
    public static void draw(DrawContext ctx, int x, int y, int w, int h, int radius,
                            int mouseX, int mouseY, float scale) {
        draw(ctx, x, y, w, h, radius, mouseX, mouseY, scale, null);
    }

    public static void draw(DrawContext ctx, int x, int y, int w, int h, int radius,
                            int mouseX, int mouseY, float scale, Preview preview) {
        drawPrimary(ctx,x,y,w,h,radius,mouseX,mouseY,scale,preview,1f);
    }

    /** Legacy standalone windows may preserve their own opacity, independently of material density. */
    public static void drawWindow(DrawContext ctx,int x,int y,int w,int h,int r,
                                  int mouseX,int mouseY,float scale,float opacity) {
        drawPrimary(ctx,x,y,w,h,r,mouseX,mouseY,scale,null,opacity);
    }

    /** Capture once per fresh world frame, including a transformed editor with a flat material. */
    private static boolean captureScene(MinecraftClient client) {
        if (failed || !freshWorld || client.world==null || !client.isFinishedLoading()) return false;
        if (sceneReady) return true;
        Framebuffer src=client.getFramebuffer();
        GpuTexture world=src.getColorAttachment();
        int w=src.textureWidth,h=src.textureHeight;
        if(world==null || w<1 || h<1) return false;
        var dev=RenderSystem.getDevice();
        if(pool==null || pool.width!=w || pool.height!=h){
            release(); pool=new Pool(dev,w,h);
        }
        lastUse=frame;
        var enc=dev.createCommandEncoder();
        enc.copyTextureToTexture(world,pool.scene.getGlTexture(),0,0,0,0,0,w,h);
        captured++; sceneReady=true;
        return true;
    }

    /** Source for optical surfaces matches the projected world, if an editor projection is active. */
    private static GpuTextureView opticalScene(){
        return canvasReady?pool.canvas.getGlTextureView():pool.scene.getGlTextureView();
    }

    private static boolean prepareScene(MinecraftClient client,LiquidAppearance.Snapshot a) {
        if (flat(a) || !captureScene(client)) return false;
        if(a.blur()>0 && !blurReady){
            var dev=RenderSystem.getDevice();
            pool.prepare(dev,true);
            var enc=dev.createCommandEncoder();
            var window=client.getWindow();
            float unit=window.getScaleFactor()*LiquidWindow.defaultScale(window.getScaledWidth(),window.getScaledHeight(),window.getScaleFactor(),Theme.uiScale);
            writeParams(enc,a,unit,0,0,0,0,0,0,0,null);
            run(enc,X,pool.ping.getGlTextureView(),opticalScene());
            run(enc,Y,pool.pong.getGlTextureView(),pool.ping.getGlTextureView());
            passes+=2; blurReady=true;
        }
        return true;
    }

    /** Before any glass or widget draws. One immutable native target; no second world render. */
    static boolean drawEditorCanvas(DrawContext ctx,int x,int y,int w,int h,
                                    double ox,double oy,double worldW,double worldH) {
        if(w<=0||h<=0||!Double.isFinite(ox)||!Double.isFinite(oy)||!Double.isFinite(worldW)
                ||!Double.isFinite(worldH)||worldW<=0||worldH<=0||primaryUsed||compactReady||blurReady)return false;
        int sw=ctx.getScaledWindowWidth(),sh=ctx.getScaledWindowHeight();
        if(sw<=0||sh<=0)return false;
        try {
            var client=MinecraftClient.getInstance();
            if(!captureScene(client))return false;
            if(!canvasReady){
                var dev=RenderSystem.getDevice();pool.prepareCanvas(dev);
                var enc=dev.createCommandEncoder();
                float gx=pool.width/(float)sw,gy=pool.height/(float)sh;
                int tint=Theme.preset.background;
                try(MemoryStack stack=MemoryStack.stackPush()){
                    ByteBuffer params=stack.malloc(UBO_BYTES);
                    params.putFloat(pool.width).putFloat(pool.height).putFloat(0).putFloat(0);
                    params.putFloat(x*gx).putFloat(y*gy).putFloat(w*gx).putFloat(h*gy);
                    params.putFloat((float)(ox*gx)).putFloat((float)(oy*gy))
                            .putFloat((float)(worldW*gx)).putFloat((float)(worldH*gy));
                    params.putFloat(((tint>>16)&255)/255f).putFloat(((tint>>8)&255)/255f)
                            .putFloat((tint&255)/255f).putFloat(0);
                    for(int i=0;i<8;i++)params.putFloat(0);
                    enc.writeToBuffer(pool.params.slice(),params.flip());
                }
                try(RenderPass pass=enc.createRenderPass(()->"Vantuz HUD editor canvas",pool.canvas.getGlTextureView(),LOAD)){
                    drawPass(pass,CANVAS,pool.scene.getGlTextureView(),null);
                }
                canvasReady=true;composites++;
            }
            // Window mode intentionally mattes the area outside the live board, rather than duplicating the world.
            ctx.drawTexturedQuad(EDITOR_CANVAS,0,0,sw,sh,0,1,1,0);
            lastCanvasUse=frame;
            return true;
        }catch(RuntimeException e){fail(e);return false;}
    }

    private static void writeParams(CommandEncoder enc,LiquidAppearance.Snapshot a,float unit,
                                    int x,int y,int w,int h,int rad,int mx,int my,Preview preview){
        float g=MinecraftClient.getInstance().getWindow().getScaleFactor();
        try(MemoryStack stack=MemoryStack.stackPush()){
            ByteBuffer params=stack.malloc(UBO_BYTES);
            params.putFloat(pool.width).putFloat(pool.height).putFloat(unit).putFloat(a.blur()*unit);
            params.putFloat(x*g).putFloat(y*g).putFloat(w*g).putFloat(h*g);
            params.putFloat(rad*g).putFloat(a.density()*.01f).putFloat(a.highlights()*.01f).putFloat(a.refraction()*.01f);
            params.putFloat(mx*g).putFloat(my*g).putFloat(a.material().ordinal()).putFloat(LiquidAppearance.light());
            if(preview!=null && preview.inside(x,y,w,h)){
                int pr=Math.clamp(preview.radius(),0,Math.min(preview.width(),preview.height())/2);
                params.putFloat(preview.x()*g).putFloat(preview.y()*g).putFloat(preview.width()*g).putFloat(preview.height()*g);
                params.putFloat(pr*g).putFloat(1).putFloat(0).putFloat(0);
            }else for(int i=0;i<8;i++)params.putFloat(0);
            enc.writeToBuffer(pool.params.slice(),params.flip());
        }
    }

    private static void drawPrimary(DrawContext ctx,int x,int y,int w,int h,int radius,
                                    int mouseX,int mouseY,float scale,Preview preview,float opacity){
        worldPreview=false;
        if(w<=0 || h<=0 || !Float.isFinite(scale) || scale<=0 || !Float.isFinite(opacity) || opacity<=0)return;
        opacity=Math.clamp(opacity,0f,1f);
        var a=LiquidAppearance.snapshot();
        int rad=Math.clamp(radius,0,Math.min(w,h)/2);
        int halo=Math.max(2,(int)Math.ceil(42*scale));
        if(!visible(ctx,x-halo,y-halo,x+(float)w+halo,y+(float)h+2*halo))return;
        // The large optical texture is never overwritten within its deferred GUI frame.
        // Secondary surfaces use one immutable compact backing instead.
        if(primaryUsed){drawCompact(ctx,x,y,w,h,rad,opacity);return;}
        try{
            MinecraftClient client=MinecraftClient.getInstance();
            if(!prepareScene(client,a)){
                if(!failed)diagnostic=flat(a)?"flat:no-optical-passes":"flat:no-fresh-world";
                if(opacity==1f)flatSheet(ctx,x,y,w,h,rad,a.density(),!flat(a));
                else flatCompact(ctx,x,y,w,h,rad,opacity,0,1,a);
                return;
            }
            var dev=RenderSystem.getDevice(); pool.prepareSheet(dev);
            var enc=dev.createCommandEncoder();
            float g=client.getWindow().getScaleFactor();
            writeParams(enc,a,g*scale,x,y,w,h,rad,mouseX,mouseY,preview);
            int x0=Math.max(0,x-halo), x1=Math.min(ctx.getScaledWindowWidth(),x+w+halo);
            int y0=Math.max(0,y-halo), y1=Math.min(ctx.getScaledWindowHeight(),y+h+2*halo);
            int sx0=Math.clamp(Math.round(x0*g),0,pool.width),sx1=Math.clamp(Math.round(x1*g),0,pool.width);
            int sy0=Math.clamp(pool.height-Math.round(y1*g),0,pool.height),sy1=Math.clamp(pool.height-Math.round(y0*g),0,pool.height);
            if(sx0>=sx1 || sy0>=sy1)return;
            try(RenderPass pass=enc.createRenderPass(()->"Vantuz glass sheet",pool.sheet.getGlTextureView(),LOAD)){
                pass.enableScissor(sx0,sy0,sx1-sx0,sy1-sy0);
                drawPass(pass,MIX,opticalScene(),a.blur()>0?pool.pong.getGlTextureView():opticalScene());
            }
            if(opacity==1f)ctx.drawTexturedQuad(SHEET,x0,y0,x1,y1,x0*g/pool.width,x1*g/pool.width,1-y0*g/pool.height,1-y1*g/pool.height);
            else textured(ctx,SHEET,x0,y0,x1,y1,Math.round(opacity*255)<<24|0xffffff);
            primaryUsed=true;composites++;
            worldPreview=preview!=null && preview.inside(x,y,w,h);
            diagnostic=a.blur()>0?"GPU:quarter-separable+edge":"GPU:edge-only";
        }catch(RuntimeException e){
            fail(e);
            if(opacity==1f)flatSheet(ctx,x,y,w,h,rad,a.density(),true);
            else flatCompact(ctx,x,y,w,h,rad,opacity,0,1,a);
        }
    }

    /** All compact surfaces sample a single immutable scene per frame, even when they overlap.
     * Local coordinates include the current GUI transform; opacity is the existing local background alpha.
     * No capture, texture, pass or quad when opacity is zero.
     */
    public static void drawCompact(DrawContext ctx,int x,int y,int w,int h,int radius,float opacity){
        drawCompact(ctx,x,y,w,h,radius,opacity,0,1);
    }
    public static void drawCompact(DrawContext ctx,int x,int y,int w,int h,int radius,float opacity,int tintARGB,int borderPx){
        if(w<=0 || h<=0 || !Float.isFinite(opacity) || opacity<=0f)return;
        opacity=Math.clamp(opacity,0f,1f);
        int rad=Math.clamp(radius,0,Math.min(w,h)/2);
        var a=LiquidAppearance.snapshot();
        var m=ctx.getMatrices();
        // Existing GUI paths use scale/translate. Unsupported non-axis transforms receive honest flat fallback.
        if(Math.abs(m.m01())>.0001f || Math.abs(m.m10())>.0001f || m.m00()<=0 || m.m11()<=0
                || !Float.isFinite(m.m00()) || !Float.isFinite(m.m11()) ||
                !Float.isFinite(m.m20()) || !Float.isFinite(m.m21())){
            flatCompact(ctx,x,y,w,h,rad,opacity,tintARGB,borderPx,a);return;
        }
        float left=x*m.m00()+m.m20(),top=y*m.m11()+m.m21();
        float right=(x+(float)w)*m.m00()+m.m20(),bottom=(y+(float)h)*m.m11()+m.m21();
        if(!visible(ctx,left,top,right,bottom))return;
        try{
            if(!prepareScene(MinecraftClient.getInstance(),a)){
                if(!failed)diagnostic=flat(a)?"flat:no-optical-passes":"flat:no-fresh-world";
                flatCompact(ctx,x,y,w,h,rad,opacity,tintARGB,borderPx,a);return;
            }
            if(!compactReady){
                var dev=RenderSystem.getDevice(); pool.prepareCompact(dev);
                var enc=dev.createCommandEncoder();
                writeParams(enc,a,MinecraftClient.getInstance().getWindow().getScaleFactor(),0,0,0,0,0,0,0,null);
                try(RenderPass pass=enc.createRenderPass(()->"Vantuz shared compact glass",pool.compact.getGlTextureView(),LOAD)){
                    drawPass(pass,SMALL,a.blur()>0?pool.pong.getGlTextureView():opticalScene(),null);
                }
                compactReady=true;composites++;
            }
            int alpha=Math.round(255*opacity);
            // Custom HUD tint is a soft chromatic modulation of the material, not a tint on content.
            int color=alpha<<24 | (tintARGB==0?0xffffff:Theme.mix(0xffffffff,tintARGB|0xff000000,0.65f)&0xffffff);
            spans(x,y,w,h,rad,(l,t,r,b)->textured(ctx,COMPACT,l,t,r,b,color));
            rim(ctx,x,y,w,h,rad,borderPx,alpha,a.highlights());
            diagnostic="GPU:shared-compact";
        }catch(RuntimeException e){fail(e);flatCompact(ctx,x,y,w,h,rad,opacity,tintARGB,borderPx,a);}
    }

    private static boolean visible(DrawContext ctx,float left,float top,float right,float bottom){
        var clip=ctx.scissorStack.peekLast();
        float l=0,t=0,r=ctx.getScaledWindowWidth(),b=ctx.getScaledWindowHeight();
        if(clip!=null){l=Math.max(l,clip.getLeft());t=Math.max(t,clip.getTop());r=Math.min(r,clip.getRight());b=Math.min(b,clip.getBottom());}
        return l<r && t<b && left<r && right>l && top<b && bottom>t;
    }
    private static void fail(RuntimeException e){
        failed=true;
        // A previous deferred quad may still reference targets. Release only next frame/reload.
        diagnostic="flat:GPU unavailable ("+e.getClass().getSimpleName()+": "+e.getMessage()+")";
        VantuzClient.LOGGER.warn("Liquid Glass optical pipeline unavailable; using flat sheet until reload: {}",diagnostic);
    }

    @FunctionalInterface private interface Span {void draw(int x0,int y0,int x1,int y1);}
    private static int inset(int r,int i){
        double dy=r-i-.5;
        return Math.max(0,(int)Math.round(r-Math.sqrt(Math.max(0,r*(double)r-dy*dy))));
    }
    private static void spans(int x,int y,int w,int h,int r,Span span){
        for(int i=0;i<r;i++){
            int off=inset(r,i);
            if(w>off*2){span.draw(x+off,y+i,x+w-off,y+i+1);span.draw(x+off,y+h-i-1,x+w-off,y+h-i);}
        }
        if(h>2*r)span.draw(x,y+r,x+w,y+h-r);
    }
    private static void textured(DrawContext ctx,Identifier id,int l,int t,int r,int b,int color){
        var m=ctx.getMatrices();
        float g=MinecraftClient.getInstance().getWindow().getScaleFactor();
        float u0=(l*m.m00()+m.m20())*g/pool.width*UV_GRID;
        float u1=(r*m.m00()+m.m20())*g/pool.width*UV_GRID;
        float v0=(1-(t*m.m11()+m.m21())*g/pool.height)*UV_GRID;
        float v1=(1-(b*m.m11()+m.m21())*g/pool.height)*UV_GRID;
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED,id,l,t,u0,v0,r-l,b-t,Math.round(u1-u0),Math.round(v1-v0),UV_GRID,UV_GRID,color);
    }

    private static void flatCompact(DrawContext ctx,int x,int y,int w,int h,int r,float opacity,int tint,int border,LiquidAppearance.Snapshot a){
        int alpha=Math.round(255*opacity);
        int tintRgb=tint!=0?tint:Theme.preset.background;
        int density=flat(a)?a.density():Math.max(76,a.density());
        int color=Theme.alpha(tintRgb,Math.round(alpha*density*.01f));
        spans(x,y,w,h,r,(l,t,rr,b)->ctx.fill(l,t,rr,b,color));
        rim(ctx,x,y,w,h,r,border,alpha,a.highlights());
    }
    private static void rim(DrawContext ctx,int x,int y,int w,int h,int r,int border,int alpha,int highlights){
        int thickness=Math.clamp(border,0,Math.min(w,h)/2);
        // Non-rasterized rounded ring; fixed small number of strips, no per-size texture cache.
        int top=Math.round(alpha*(.22f+.30f*Math.clamp(highlights,0,100)*.01f));
        int bottom=Math.round(alpha*.20f);
        for(int n=0;n<thickness;n++){
            int ix=x+n,iy=y+n,iw=w-2*n,ih=h-2*n,ir=Math.max(0,r-n);
            if(iw<=0 || ih<=0)break;
            int edge=Theme.alpha(0xffdae7f7,top),lower=Theme.alpha(0xffdae7f7,bottom);
            if(ir==0){
                ctx.fill(ix,iy,ix+iw,iy+1,edge); if(ih>1)ctx.fill(ix,iy+ih-1,ix+iw,iy+ih,lower);
                if(ih>2){ctx.fill(ix,iy+1,ix+1,iy+ih-1,edge);if(iw>1)ctx.fill(ix+iw-1,iy+1,ix+iw,iy+ih-1,lower);}
                continue;
            }
            for(int i=0;i<ir;i++){
                int off=inset(ir,i), prev=i==0?iw/2:inset(ir,i-1);
                int len=Math.min(Math.max(1,prev-off),Math.max(1,iw/2-off));
                if(i==0){ctx.fill(ix+off,iy,ix+iw-off,iy+1,edge);ctx.fill(ix+off,iy+ih-1,ix+iw-off,iy+ih,lower);}
                else{
                    ctx.fill(ix+off,iy+i,ix+off+len,iy+i+1,edge);
                    ctx.fill(ix+iw-off-len,iy+i,ix+iw-off,iy+i+1,lower);
                    ctx.fill(ix+off,iy+ih-i-1,ix+off+len,iy+ih-i,lower);
                    ctx.fill(ix+iw-off-len,iy+ih-i-1,ix+iw-off,iy+ih-i,lower);
                }
            }
            if(ih>2*ir){ctx.fill(ix,iy+ir,ix+1,iy+ih-ir,edge);if(iw>1)ctx.fill(ix+iw-1,iy+ir,ix+iw,iy+ih-ir,lower);}
        }
    }

    private static void run(CommandEncoder enc, RenderPipeline pipeline, GpuTextureView dst,
                            GpuTextureView src) {
        try (RenderPass pass = enc.createRenderPass(() -> "Vantuz glass blur", dst, LOAD)) {
            drawPass(pass, pipeline, src, null);
        }
    }
    private static void drawPass(RenderPass pass, RenderPipeline pipeline, GpuTextureView src, GpuTextureView soft) {
        pass.setPipeline(pipeline);
        pass.setUniform("Glass", pool.params);
        var linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        pass.bindTexture("Scene", src, linear);
        if (soft != null) pass.bindTexture("SoftScene", soft, linear);
        pass.draw(0, 3);
    }

    private static final class Target extends AbstractTexture {
        Target(GpuDevice dev, String label, int w, int h) {
            try {
                glTexture = dev.createTexture("Vantuz " + label, GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST,
                        TextureFormat.RGBA8, w, h, 1, 1);
                glTextureView = dev.createTextureView(glTexture);
                sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
                allocations++;
            } catch (RuntimeException e) { close(); throw e; }
        }
        @Override public void close() {
            if (glTextureView != null) { glTextureView.close(); glTextureView=null; }
            if (glTexture != null) { glTexture.close(); glTexture=null; }
        }
    }

    private static final class Pool {
        final int width, height;
        Target scene, sheet, ping, pong, compact, canvas;
        GpuBuffer params;
        boolean registered, compactRegistered, canvasRegistered, checkedBlur;
        Pool(GpuDevice dev, int w, int h) {
            width=w; height=h;
            try {
                params=dev.createBuffer(() -> "Vantuz glass parameters", GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_UNIFORM, UBO_BYTES);
                scene=new Target(dev,"pre-UI scene",w,h);
            } catch (RuntimeException e) { close(); throw e; }
        }
        void prepareCanvas(GpuDevice dev){
            if(canvas!=null)return;
            if(!dev.precompilePipeline(CANVAS).isValid())throw new IllegalStateException("Invalid HUD editor canvas shader");
            canvas=new Target(dev,"HUD editor canvas",width,height);
            MinecraftClient.getInstance().getTextureManager().registerTexture(EDITOR_CANVAS,canvas);canvasRegistered=true;
        }
        void prepareSheet(GpuDevice dev){
            if(sheet!=null)return;
            if(!dev.precompilePipeline(MIX).isValid())throw new IllegalStateException("Invalid composite shader");
            sheet=new Target(dev,"glass sheet",width,height);
            MinecraftClient.getInstance().getTextureManager().registerTexture(SHEET,sheet);registered=true;
        }
        void prepareCompact(GpuDevice dev){
            if(compact!=null)return;
            if(!dev.precompilePipeline(SMALL).isValid())throw new IllegalStateException("Invalid compact shader");
            compact=new Target(dev,"shared compact glass",Math.max(1,(width+3)/4),Math.max(1,(height+3)/4));
            MinecraftClient.getInstance().getTextureManager().registerTexture(COMPACT,compact);compactRegistered=true;
        }
        int targets(){return (scene==null?0:1)+(sheet==null?0:1)+(ping==null?0:1)+(pong==null?0:1)+(compact==null?0:1)+(canvas==null?0:1);}
        long bytes(){
            long full=(long)width*height*4,quarter=(long)((width+3)/4)*((height+3)/4)*4;
            return full*((scene==null?0:1)+(sheet==null?0:1)+(canvas==null?0:1))+quarter*((ping==null?0:1)+(pong==null?0:1)+(compact==null?0:1));
        }
        void prepare(GpuDevice dev, boolean blur) {
            if (!blur || ping != null) return;
            if (!checkedBlur && (!dev.precompilePipeline(X).isValid() || !dev.precompilePipeline(Y).isValid()))
                throw new IllegalStateException("Invalid blur shader");
            checkedBlur=true;
            int w=Math.max(1,(width+3)/4), h=Math.max(1,(height+3)/4);
            ping=new Target(dev,"glass X",w,h);
            pong=new Target(dev,"glass Y",w,h);
        }
        void releaseCanvas(){
            if(canvasRegistered) MinecraftClient.getInstance().getTextureManager().destroyTexture(EDITOR_CANVAS);
            else if(canvas!=null) canvas.close();
            canvas=null;canvasRegistered=false;
        }
        void close() {
            if (registered) MinecraftClient.getInstance().getTextureManager().destroyTexture(SHEET);
            else if (sheet!=null) sheet.close();
            if(compactRegistered)MinecraftClient.getInstance().getTextureManager().destroyTexture(COMPACT);
            else if(compact!=null)compact.close();
            releaseCanvas();
            if(scene!=null)scene.close();
            if (ping!=null) ping.close();
            if (pong!=null) pong.close();
            if (params!=null) params.close();
        }
    }

    private static void flatSheet(DrawContext ctx,int x,int y,int w,int h,int r,int density,boolean fallback) {
        int base = (Math.round(255*Math.max(fallback ? .76f : .20f,density/100f))<<24) | 0x091122;
        // Only solid GUI quads. Never rasterise a new full-size rounded texture while dragging.
        if (r<1 || w<3 || h<3) { ctx.fill(x,y,x+w,y+h,base); return; }
        // Draw non-overlapping spans: translucent graphite must not accumulate at the corners.
        for(int i=0;i<r;i++) {
            double dy=r-i-.5;
            int inset=(int)Math.round(r-Math.sqrt(Math.max(0,r*(double)r-dy*dy)));
            int left=x+inset, right=x+w-inset;
            if (left<right) { ctx.fill(left,y+i,right,y+i+1,base); ctx.fill(left,y+h-i-1,right,y+h-i,base); }
        }
        if(h>2*r)ctx.fill(x,y+r,x+w,y+h-r,base);
        int edge=0x5CDAE7F7;
        ctx.fill(x+r,y,x+w-r,y+1,edge); ctx.fill(x+r,y+h-1,x+w-r,y+h,0x3CDAE7F7);
        ctx.fill(x,y+r,x+1,y+h-r,0x40DAE7F7); ctx.fill(x+w-1,y+r,x+w,y+h-r,0x36DAE7F7);
        for(int i=1;i<r;i++) {
            double dy=r-i-.5;
            int off=(int)Math.round(r-Math.sqrt(Math.max(0,r*(double)r-dy*dy)));
            int n=(int)Math.round(r-Math.sqrt(Math.max(0,r*(double)r-(dy+1)*(dy+1))));
            int len=Math.max(1,n-off);
            ctx.fill(x+off,y+i,x+off+len,y+i+1,edge);
            ctx.fill(x+w-off-len,y+i,x+w-off,y+i+1,edge);
            ctx.fill(x+off,y+h-i-1,x+off+len,y+h-i,0x3CDAE7F7);
            ctx.fill(x+w-off-len,y+h-i-1,x+w-off,y+h-i,0x3CDAE7F7);
        }
    }
}
