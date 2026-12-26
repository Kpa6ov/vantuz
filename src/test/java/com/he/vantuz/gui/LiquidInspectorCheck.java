package com.he.vantuz.gui;

import com.he.vantuz.gui.crosshair.CrosshairSettings;
import java.util.Map;

/** Pure regression checks. No singleton, game profile or texture manager is opened. */
public final class LiquidInspectorCheck {
    private static int checks;
    private static void must(boolean test){checks++;if(!test)throw new AssertionError("case "+checks);}
    public static void main(String[] args) {
        var def=CrosshairSettings.defaults();
        for (var r:LiquidCrosshairControls.Range.values()){
            must(r.sample(-1)==r.min && r.sample(10)==r.max);
            must(r.sample(Double.NaN)==r.min);
            double prev=-1;
            for(int i=0;i<=200;i++){
                double n=r.sample(i/200d);
                must(n>=prev && n>=r.min && n<=r.max && def.with(r.field,n).number(r.field)==n);prev=n;
            }
        }
        var png=def.withAll(Map.of("shape",8,"png","data:image/png;base64,AA==","file","sample.png","angle",37,"hit",true));
        var adjusted=png.withAll(Map.of("gap",13,"size",23,"mode",2,"dot",false));
        var reset=LiquidCrosshairControls.reset(adjusted);
        must(reset.integer("shape")==8 && reset.text("file").equals("sample.png") && reset.text("png").equals(png.text("png")));
        must(reset.integer("angle")==37 && reset.flag("hit") && reset.flag("dot")==def.flag("dot"));
        must(reset.integer("gap")==def.integer("gap") && reset.integer("size")==def.integer("size") && reset.integer("mode")==def.integer("mode"));
        must(LiquidCrosshairControls.reset(def)==def);
        must(LiquidCrosshairControls.kd(8,5).equals("1,60"));
        must(LiquidCrosshairControls.kd(0,5).equals("0,00"));
        must(LiquidCrosshairControls.kd(8,0).equals("—") && LiquidCrosshairControls.kd(-1,5).equals("—"));
        String[] names={"Cross","Circle","Dot","Brackets"};
        for(int i=0;i<names.length;i++)must(CrosshairEditorLayout.SHAPES[LiquidCrosshairControls.FORMS[i]].equals(names[i]));
        System.out.println("LiquidInspectorCheck: "+checks+" PASS");
    }
}
