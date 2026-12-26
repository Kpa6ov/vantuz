package com.he.vantuz.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Global visual preferences. No model, profile or world code is executed when a style changes. */
public final class LiquidAppearance {
    private LiquidAppearance() {}
    public enum Material { LIQUID, FROST, GRAPHITE }
    /** The five rows in mat()/effect(); the rim row controls both optical effects. */
    public record Snapshot(Material material,int blur,int density,int radius,int highlights,int refraction,int animationMs) {
        public Snapshot {
            material = material == null ? Material.LIQUID : material;
            blur=bound(blur,0,48); density=bound(density,20,100); radius=bound(radius,6,36);
            highlights=bound(highlights,0,100); refraction=bound(refraction,0,100); animationMs=bound(animationMs,0,350);
        }
        public Snapshot withRow(int row, int n) {
            return switch(row) {
                case 0 -> new Snapshot(material,n,density,radius,highlights,refraction,animationMs);
                case 1 -> new Snapshot(material,blur,n,radius,highlights,refraction,animationMs);
                case 2 -> new Snapshot(material,blur,density,n,highlights,refraction,animationMs);
                case 3 -> new Snapshot(material,blur,density,radius,n,n,animationMs);
                case 4 -> new Snapshot(material,blur,density,radius,highlights,refraction,n);
                default -> throw new IllegalArgumentException("Unknown appearance row");
            };
        }
    }
    private static int bound(int n,int lo,int hi){return Math.max(lo,Math.min(hi,n));}
    public static final int INITIAL_ACCENT = 0xff86f5ce;
    public static Snapshot preset(Material mode) {
        return switch(mode) {
            case LIQUID -> new Snapshot(mode,22,60,28,56,56,170);
            case FROST -> new Snapshot(mode,40,73,23,24,24,170);
            case GRAPHITE -> new Snapshot(mode,0,96,14,0,0,170);
        };
    }
    private static Snapshot current=preset(Material.LIQUID);
    private static int light;
    public static Snapshot snapshot(){return current;}
    public static void set(Snapshot value){current=value == null ? preset(Material.LIQUID) : value;}
    public static int light(){return light;}
    public static void setLight(int value){light=bound(value,0,2);}
    public static void reset(){set(preset(Material.LIQUID));light=0;}
    private record Style(Snapshot glass,int argb,int light){}
    private static final java.util.List<Style> saved=new java.util.ArrayList<>();
    private static final int LIMIT=32;
    public static boolean remember(int accent){
        if(saved.size()>=LIMIT)return false;
        saved.add(new Style(current,accent|0xff000000,light));return true;
    }
    public static boolean hasSaved(){return !saved.isEmpty();}
    public static int savedCount(){return saved.size();}
    public static int savedAccent(int index){return saved.get(index).argb;}
    /** Null denotes an empty slot. Opaque black is a valid user accent. */
    public static Integer restore(){return restore(saved.size()-1);}
    public static Integer restore(int index){
        if(index<0||index>=saved.size())return null;
        Style style=saved.get(index);set(style.glass);setLight(style.light);return style.argb;
    }
    private static int number(JsonObject o,String key,int fallback) {
        if(o==null) return fallback;
        JsonElement e=o.get(key);
        if(e==null||!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isNumber())return fallback;
        try{return e.getAsBigDecimal().intValueExact();}catch(NumberFormatException|ArithmeticException ex){return fallback;}
    }
    private static Snapshot from(JsonObject o) {
        Material m=Material.LIQUID;
        if(o!=null && o.has("material") && o.get("material").isJsonPrimitive() && o.getAsJsonPrimitive("material").isString()) {
            try{m=Material.valueOf(o.get("material").getAsString());}catch(IllegalArgumentException ignored){}
        }
        Snapshot p=preset(m);
        return new Snapshot(m,number(o,"blur",p.blur),number(o,"density",p.density),number(o,"radius",p.radius),
                number(o,"highlights",p.highlights),number(o,"refraction",p.refraction),number(o,"animationMs",p.animationMs));
    }
    private static JsonObject json(Snapshot s) {
        JsonObject o=new JsonObject();o.addProperty("material",s.material.name());o.addProperty("blur",s.blur);
        o.addProperty("density",s.density);o.addProperty("radius",s.radius);o.addProperty("highlights",s.highlights);
        o.addProperty("refraction",s.refraction);o.addProperty("animationMs",s.animationMs);return o;
    }
    public static JsonObject write(){JsonObject o=json(current);o.addProperty("light",light);
        com.google.gson.JsonArray styles=new com.google.gson.JsonArray();
        for(Style s:saved){JsonObject slot=json(s.glass);slot.addProperty("accent",s.argb);slot.addProperty("light",s.light);styles.add(slot);}
        o.add("styles",styles);return o;
    }
    public static void read(JsonElement e){
        JsonObject o=(e!=null && e.isJsonObject())?e.getAsJsonObject():null;
        set(from(o));setLight(number(o,"light",0));saved.clear();
        if(o!=null && o.has("styles") && o.get("styles").isJsonArray()){
            var slots=o.getAsJsonArray("styles");
            for(int i=0;i<Math.min(LIMIT,slots.size());i++) {
                if(!slots.get(i).isJsonObject())continue;
                JsonObject slot=slots.get(i).getAsJsonObject();int accent=number(slot,"accent",0);
                if((accent>>>24)==255)saved.add(new Style(from(slot),accent,bound(number(slot,"light",0),0,2)));
            }
        }
    }
}
