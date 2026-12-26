package com.he.vantuz.gui;

import net.minecraft.client.gui.DrawContext;

/** Live world projection only. At 1:1 the actual game framebuffer is already the correct view. */
final class HudWorldBackdrop {
    private HudWorldBackdrop() {}
    static void draw(DrawContext context,HudBoardLayout board){
        if(board.scale()==1.0 && board.ox()==0 && board.oy()==0
                && board.x()==0 && board.y()==0
                && board.w()==board.screenW() && board.h()==board.screenH())return;
        LiquidSurface.drawEditorCanvas(context,board.x(),board.y(),board.w(),board.h(),
                board.ox(),board.oy(),board.screenW()*board.scale(),board.screenH()*board.scale());
    }
}
