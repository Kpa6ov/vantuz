package com.he.vantuz.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class LiquidAppearanceCheck {
    private static int checks;
    private static void test(boolean b){if(!b)throw new AssertionError("case "+checks);checks++;}
    public static void main(String[] args) {
        var liquid=LiquidAppearance.Material.LIQUID;var frost=LiquidAppearance.Material.FROST;var graphite=LiquidAppearance.Material.GRAPHITE;
        var def=LiquidAppearance.preset(liquid);
        test(def.equals(new LiquidAppearance.Snapshot(liquid,22,60,28,56,56,170)));
        test(LiquidAppearance.preset(frost).equals(new LiquidAppearance.Snapshot(frost,40,73,23,24,24,170)));
        test(LiquidAppearance.preset(graphite).equals(new LiquidAppearance.Snapshot(graphite,0,96,14,0,0,170)));
        for(int i=0;i<5;i++){
            int[] lo={0,20,6,0,0},hi={48,100,36,100,350};
            test(def.withRow(i,-200).equals(def.withRow(i,lo[i])));
            test(def.withRow(i,999).equals(def.withRow(i,hi[i])));
        }
        LiquidAppearance.read(null);test(LiquidAppearance.snapshot().equals(def));test(!LiquidAppearance.hasSaved());
        test(LiquidAppearance.restore()==null);
        for(int j=0;j<32;j++){LiquidAppearance.set(def.withRow(0,j));LiquidAppearance.setLight(j%3);test(LiquidAppearance.remember(0xff000000|j));}
        test(!LiquidAppearance.remember(0xffaabbcc));test(LiquidAppearance.savedCount()==32);
        var encoded=LiquidAppearance.write();LiquidAppearance.read(JsonParser.parseString(encoded.toString()));
        test(LiquidAppearance.write().equals(encoded));
        for(int j=0;j<32;j++){test(LiquidAppearance.savedAccent(j)==(0xff000000|j));test(LiquidAppearance.restore(j)==(0xff000000|j));test(LiquidAppearance.snapshot().blur()==j);test(LiquidAppearance.light()==j%3);}
        LiquidAppearance.reset();test(LiquidAppearance.snapshot().equals(def));test(LiquidAppearance.savedCount()==32);
        var bad=JsonParser.parseString("{\"material\":false,\"radius\":1e100,\"blur\":{},\"refraction\":\"NaN\",\"density\":4.3,\"styles\":[null,17,{}, {\"accent\":33}],\"animationMs\":-10,\"light\":16}");
        LiquidAppearance.read(bad);test(LiquidAppearance.snapshot().equals(def.withRow(4,0)));test(!LiquidAppearance.hasSaved());test(LiquidAppearance.light()==2);
        JsonObject o=new JsonObject();o.addProperty("material","FROST");o.addProperty("blur",99);o.addProperty("density",1);
        JsonArray arr=new JsonArray();for(int i=0;i<100;i++){JsonObject s=new JsonObject();s.addProperty("accent",-1);arr.add(s);}o.add("styles",arr);
        LiquidAppearance.read(o);test(LiquidAppearance.savedCount()==32);test(LiquidAppearance.snapshot().blur()==48&&LiquidAppearance.snapshot().density()==20);
        for(boolean initial:new boolean[]{false,true}){
            var anim=new LiquidControls.Motion(initial);long now=10_000_000_000L;
            test(anim.at(!initial,now,0)==(!initial?1f:0f));
            float a=anim.at(initial,now+1,170);float b=anim.at(initial,now+90_000_000L,170);float c=anim.at(initial,now+200_000_000L,170);
            test(a!=c);test(Math.min(a,c)<b&&b<Math.max(a,c));test(c==(initial?1f:0f));
        }
        test(LiquidControls.contrast(0xff000000)!=LiquidControls.contrast(0xffffffff));
        System.out.println("PASS LiquidAppearanceCheck: "+checks+" assertions");
    }
}
