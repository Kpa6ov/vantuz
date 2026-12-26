package com.he.vantuz.gui;

public class HudSearchCheck {
    private static int n;
    private static void eq(String expected,String got){
        n++;if(!expected.equals(got))throw new AssertionError("case "+n+" expected length "+expected.length()+" got "+got.length());
    }
    public static void main(String[] args) {
        String q="";
        for(String event:new String[]{"Fight"," ","Tracker"})q=HudEditorChrome.appendSearch(q,event);
        eq("Fight Tracker",q);
        eq("Statistics HUD",HudEditorChrome.appendSearch("Statistics ","HUD"));
        eq("Ста тистика",HudEditorChrome.appendSearch("Ста ","тистика"));
        eq("a b",HudEditorChrome.appendSearch("a","\t \nb\r"));
        eq("ab",HudEditorChrome.appendSearch("a","\u0000\u0007\u0085\u2028\u2029\u200D\u202E"+"b"));
        eq("abc",HudEditorChrome.appendSearch("a","\uD800b\uDC00c"));
        eq("e\u0301",HudEditorChrome.appendSearch("","e\u0301"));
        eq("玩家",HudEditorChrome.appendSearch("","玩家"));
        String emoji=new String(Character.toChars(0x1F604));
        eq(emoji,HudEditorChrome.appendSearch("",emoji));
        eq("x".repeat(36),HudEditorChrome.appendSearch("x".repeat(35),"xx"));
        eq("x".repeat(35),HudEditorChrome.appendSearch("x".repeat(35),emoji));
        eq("x".repeat(34)+emoji,HudEditorChrome.appendSearch("x".repeat(34),emoji+"z"));
        eq("x".repeat(36),HudEditorChrome.appendSearch("x".repeat(36)," "));
        eq(" ",HudEditorChrome.appendSearch(""," "));
        System.out.println("PASS "+n+" search composition, control, whitespace, and UTF16 bound checks");
    }
}

