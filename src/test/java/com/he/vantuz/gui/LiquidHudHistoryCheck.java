package com.he.vantuz.gui;

import com.he.vantuz.module.extras.TargetHUD;
import java.util.List;

/** No real game/config; checks the production history, preserving unrelated visual settings. */
public final class LiquidHudHistoryCheck {
    public static void main(String[] args) {
        var t=new TargetHUD();
        t.setOffset(13,-7);
        var h=new HudHistory(List.of(t));
        assert !t.isEnabled() && t.layout.is("Detailed");
        h.edit(()->t.setOffset(-29,46));
        h.edit(()->t.layout.set("Dynamic"));
        h.resetPositions();
        assert t.offsetX()==13 && t.offsetY()==-7 && t.layout.is("Dynamic");
        h.step(false);
        assert t.offsetX()==-29 && t.offsetY()==46 && t.layout.is("Dynamic");
        h.step(false); assert t.layout.is("Detailed");
        h.step(true); assert t.layout.is("Dynamic");
        h.edit(()->t.layout.set("Minimal"));h.step(false);assert t.layout.is("Dynamic");
        assert !t.isEnabled();
        System.out.println("HUD history PASS: non-grid/negative offsets, reset positions only, undo and redo modes, disabled unchanged");
    }
}
