package com.he.vantuz.gui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.*;
import net.minecraft.client.gui.render.state.special.SpecialGuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * One native extraction of a HUD widget. Keep quads, styled text and item models in
 * submission order, before vanilla sorts its overlapping layers. No framebuffer copy:
 * the detail view remains sharp even when the canvas is zoomed out or clipped.
 * Valid only during the frame which owns these texture views and keyed item models.
 */
final class HudPreviewFrame extends GuiRenderState {
    private final List<GuiElementRenderState> elements = new ArrayList<>();
    private boolean unsupported;

    @Override public void addSimpleElement(SimpleGuiElementRenderState s) {
        if (s instanceof ColoredQuadGuiElementRenderState || s instanceof TexturedQuadGuiElementRenderState
                || s instanceof TiledTexturedQuadGuiElementRenderState) elements.add(s);
        else unsupported = true;
    }
    @Override public void addItem(ItemGuiElementRenderState s) { elements.add(s); }
    @Override public void addText(TextGuiElementRenderState s) { elements.add(s); }
    @Override public void addSpecialElement(SpecialGuiElementRenderState s) { unsupported = true; }

    boolean empty() { return elements.isEmpty(); }
    boolean supported() { return !unsupported; }

    /** Widget-local nested scissor mapped to this view AND intersected with its parent. */
    static ScreenRect clip(ScreenRect own, Matrix3x2fc transform, ScreenRect parent) {
        if (own == null) return parent;
        ScreenRect local = own.transformEachVertex(transform);
        if (parent == null) return local;
        ScreenRect overlap = parent.intersection(local);
        return overlap == null ? ScreenRect.empty() : overlap;
    }

    private static Matrix3x2f pose(Matrix3x2fc transform, Matrix3x2fc own) {
        return new Matrix3x2f(transform).mul(own);
    }

    void submit(DrawContext target, Matrix3x2fc t) {
        submit(target.state,target.scissorStack.peekLast(),t);
    }

    void submit(GuiRenderState out, ScreenRect parent, Matrix3x2fc t) {
        for (var element : elements) {
            switch (element) {
                case ColoredQuadGuiElementRenderState q -> out.addSimpleElement(new ColoredQuadGuiElementRenderState(
                        q.pipeline(), q.textureSetup(), pose(t,q.pose()), q.x0(), q.y0(), q.x1(), q.y1(),
                        q.col1(), q.col2(), clip(q.scissorArea(), t, parent)));
                case TexturedQuadGuiElementRenderState q -> out.addSimpleElement(new TexturedQuadGuiElementRenderState(
                        q.pipeline(), q.textureSetup(), pose(t,q.pose()), q.x1(), q.y1(), q.x2(), q.y2(),
                        q.u1(), q.u2(), q.v1(), q.v2(), q.color(), clip(q.scissorArea(), t, parent)));
                case TiledTexturedQuadGuiElementRenderState q -> out.addSimpleElement(new TiledTexturedQuadGuiElementRenderState(
                        q.pipeline(), q.textureSetup(), pose(t,q.pose()), q.tileWidth(),q.tileHeight(),
                        q.x0(), q.y0(), q.x1(), q.y1(), q.u0(), q.u1(), q.v0(), q.v1(), q.color(),
                        clip(q.scissorArea(), t, parent)));
                case ItemGuiElementRenderState i -> out.addItem(new ItemGuiElementRenderState(i.name(),
                        pose(t,i.pose()), i.state(), i.x(), i.y(), clip(i.scissorArea(), t, parent)));
                case TextGuiElementRenderState s -> out.addText(new TextGuiElementRenderState(s.textRenderer,
                        s.orderedText, pose(t,s.matrix), s.x, s.y, s.color, s.backgroundColor, s.shadow,
                        false, clip(s.clipBounds, t, parent)));
                default -> throw new AssertionError("Unexpected recorded HUD state: " + element.getClass());
            }
        }
    }
}
