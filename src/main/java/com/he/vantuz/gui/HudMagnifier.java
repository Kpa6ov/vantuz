package com.he.vantuz.gui;

import com.he.vantuz.module.Module;
import com.he.vantuz.module.extras.Nametags;
import com.he.vantuz.module.extras.TargetHUD;
import com.he.vantuz.module.render.*;
import com.he.vantuz.statistics.Statistics;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import org.joml.Matrix3x2f;

/** The canvas and magnifier share a frame; the magnifier never calls a module's lifecycle or renderer. */
final class HudMagnifier {
    private enum Source {
        LIVE("В игре"), SAMPLE("Пример"), EMPTY("Нет данных"), WORLD("Над игроком");
        final String label;
        Source(String label) { this.label = label; }
    }
    private record View(Module owner, HudPreviewFrame frame, int x, int y, int w, int h) {}
    private static final Map<Module,Source> sources = new IdentityHashMap<>();
    private static Module wanted;
    private static View selected;

    private HudMagnifier() {}

    static void watch(Module owner) { wanted = owner; }
    static boolean watches(Module owner) { return wanted != null && wanted == owner; }
    static void beginFrame() { selected = null; sources.clear(); }
    static void clear() { beginFrame(); wanted = null; }
    static boolean isSample(Module owner) { return sources.get(owner) == Source.SAMPLE; }
    static String status(Module owner) { return sources.getOrDefault(owner,Source.EMPTY).label; }

    /** Source coordinates are real native logical GUI pixels, independent of board zoom. */
    static void paint(DrawContext board, Module owner, boolean keep) {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean pin = keep && watches(owner);
        if (owner instanceof Nametags tags) {
            if (pin) prepareNameplate(client,tags);
            return; // Real plates are drawn at their entity projection by OverheadHud.
        }
        if (!(owner instanceof HudWidget || owner instanceof TargetHUD || owner instanceof HudStats)) return;
        float outer = owner instanceof HudWidget widget ? widget.renderScale() : 1f;
        // The normal/full-size board uses the existing native path. Capture only the inspected
        // widget, special empty inventory readout or scaling about a live, newly measured pivot.
        boolean record = pin || owner instanceof HudStats || outer != 1f;
        var frame = record ? new HudPreviewFrame() : null;
        DrawContext context = record ? new DrawContext(client,frame,0,0) : board;
        Source source;
        if (owner instanceof TargetHUD target) {
            source = target.renderEditor(context) ? Source.LIVE : Source.SAMPLE;
        } else if (owner instanceof HudStats stats) {
            stats.renderHud(context);
            if (frame.empty()) {
                stats.renderPreview(context);
                source = Source.SAMPLE;
            } else source = Source.LIVE;
        } else {
            source = widget(context, (HudWidget)owner, client);
        }
        sources.put(owner, source);
        if (frame == null) return;
        HudBox box = HudBox.of(owner);
        Matrix3x2f boardPose = new Matrix3x2f(board.getMatrices());
        if (outer != 1f) boardPose.translate(box.x(),box.y()).scale(outer).translate(-box.x(),-box.y());
        frame.submit(board,boardPose);
        if (pin && frame.supported() && !frame.empty()) {
            int w = owner instanceof HudWidget widget ? widget.widgetWidth() : box.w();
            int h = owner instanceof HudWidget widget ? widget.widgetHeight() : box.h();
            selected = new View(owner,frame,box.x(),box.y(),Math.max(1,w),Math.max(1,h));
        }
    }

    private static Source widget(DrawContext ctx, HudWidget w, MinecraftClient mc) {
        if (w instanceof StatisticsHud stats) {
            stats.renderWidget(ctx,true); // Real common/filtered summary or dashes, including when disabled.
            return Statistics.allSummary(stats.currentOnly.get()).available() ? Source.LIVE : Source.EMPTY;
        }
        if (w instanceof MediaPlayer player) {
            player.renderWidget(ctx,true); // Only cached track; built-in preview artwork when absent.
            return player.hasEditorTrack() ? Source.LIVE : Source.SAMPLE;
        }
        if (w instanceof FightTracker fight) {
            fight.renderWidget(ctx,true); // Instantaneous display of last published duel, no timer tick.
            return fight.hasEditorFight() ? Source.LIVE : Source.SAMPLE;
        }
        if (w instanceof Notifications notices) {
            return notices.renderEditor(ctx) ? Source.LIVE : Source.SAMPLE;
        }
        boolean sample = mc.player == null || mc.world == null || w instanceof WorldWidgets.Container
                || (w instanceof SimpleWidgets.Speed && !w.isEnabled());
        if (!sample && w instanceof WorldWidgets.Inventory) {
            sample = true;
            for (int slot = 9; slot < 36; slot++) if (!mc.player.getInventory().getStack(slot).isEmpty()) {
                sample = false; break;
            }
        }
        if (!sample) {
            if (w instanceof StaffWidget staff) staff.renderEditor(ctx); // Paint, don't announce.
            else w.renderWidget(ctx,false);
            if (w.widgetHeight() > 0) return Source.LIVE;
        }
        // An empty dynamic list submitted no rows. Use its own example, never invent a second layout.
        w.renderWidget(ctx,true);
        return Source.SAMPLE;
    }

    private static void prepareNameplate(MinecraftClient mc, Nametags tags) {
        Nameplate.Data data = null;
        if (mc.world != null && mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof AbstractClientPlayerEntity player && player.getEntityWorld() == mc.world)
            data = tags.nameplate(player);
        boolean sample = data == null;
        if (sample) data = OverheadPreview.nameSample(tags);
        var layout = Nameplate.layout(mc.textRenderer,data,tags.plateOpacity.get().intValue(),data.plateScale,4096);
        if (layout.width() < 1 || layout.height() < 1) return;
        var frame = new HudPreviewFrame();
        var ctx = new DrawContext(mc,frame,0,0);
        Nameplate.draw(ctx,mc.textRenderer,layout,layout.width()/2,layout.height());
        selected = new View(tags,frame,0,0,layout.width(),layout.height());
        sources.put(tags,sample ? Source.SAMPLE : Source.WORLD);
    }

    static void draw(DrawContext ctx, Module owner, int x, int y, int w, int h, float zoom) {
        if (w < 1 || h < 1) return;
        View view = selected;
        if (view == null || view.owner != owner) {
            var tr = MinecraftClient.getInstance().textRenderer;
            UiFont.SMALL.drawCenteredY(ctx,tr,UiFont.SMALL.trim(tr,"Нет данных",w),x+w/2,y+h/2,Theme.TEXT_DIM);
            return;
        }
        float scale = fit(view.w,view.h,w,h,zoom);
        float left = x + (w - view.w*scale)*.5f, top = y + (h - view.h*scale)*.5f;
        ctx.enableScissor(x,y,x+w,y+h);
        try {
            view.frame.submit(ctx,new Matrix3x2f(ctx.getMatrices()).translate(left,top)
                    .scale(scale).translate(-view.x,-view.y));
        } finally { ctx.disableScissor(); }
    }

    static float fit(int fromW, int fromH, int toW, int toH, float zoom) {
        if (fromW < 1 || fromH < 1 || toW < 1 || toH < 1) return 1f;
        return Math.min(toW/(float)fromW,toH/(float)fromH) *
                (Float.isFinite(zoom) ? Math.clamp(zoom,.25f,8f) : 1f);
    }
}
