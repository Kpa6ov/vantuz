package com.he.vantuz.module.extras;

import net.minecraft.screen.slot.SlotActionType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** No window or network. The endpoints, gates and identity checks below call production code. */
public final class InventoryHelperCheck {
    private static int assertions;
    private static final Object SOURCE = new Object(), OTHER = new Object();
    private static final List<TransferDrag.Cell> GRID = grid();
    private static final int COLS = 9;

    private static List<TransferDrag.Cell> grid() {
        var cells = new ArrayList<TransferDrag.Cell>();
        for (int id = 0; id < 45; id++) cells.add(new TransferDrag.Cell(id, 18*(id%COLS), 18*(id/COLS)));
        return List.copyOf(cells);
    }

    private static void test(boolean ok, String name) {
        assertions++;
        if (!ok) throw new AssertionError(name);
    }

    private static List<Integer> path(int from, double x, double y, double tx, double ty) {
        var g = new TransferDrag();
        var got = new ArrayList<Integer>();
        g.start(SOURCE, from, x, y, GRID);
        g.visit(tx, ty, (id, px, py) -> {
            var c = GRID.get(id);
            test(px >= c.left() && px < c.left()+18 && py >= c.top() && py < c.top()+18, "probe interior");
            test(!g.claim(OTHER,id), "foreign inventory");
            if (g.claim(SOURCE,id)) got.add(id);
        });
        int unique = got.size();
        g.visit(x, y, (id, px, py) -> { if (g.claim(SOURCE,id)) got.add(id); });
        test(got.size() == unique, "roundtrip not unique: "+got);
        return got;
    }

    private static void linesAndEdges() {
        for (int a=0;a<9;a++) for (int b=0;b<9;b++) {
            var exp=new ArrayList<Integer>();
            for(int i=a;i!=b;) {i+=Integer.signum(b-a);exp.add(i);}
            test(path(a,9+18*a,9,9+18*b,9).equals(exp), "horizontal "+a+" "+b);
        }
        for(int a=0;a<5;a++) for(int b=0;b<5;b++) {
            var exp=new ArrayList<Integer>();
            for(int i=a;i!=b;) {i+=Integer.signum(b-a);exp.add(9*i);}
            test(path(9*a,9,9+18*a,9,9+18*b).equals(exp), "vertical "+a+" "+b);
        }
        test(path(0,9,9,63,81).equals(List.of(9,10,19,20,29,30,39)), "short corner clip");
        test(path(39,63,81,9,9).equals(List.of(30,29,20,19,10,9,0)), "reverse short corner clip");
        test(path(0,9,9,81,81).equals(List.of(10,20,30,40)), "shared corner");
        test(path(9,9,18,81,18).equals(List.of(10,11,12,13)), "horizontal seam half open");
        test(path(1,18,9,18,81).equals(List.of(10,19,28,37)), "vertical seam half open");
        test(path(0,9,9,18,9).equals(List.of(1)), "inclusive endpoint");
        test(path(1,27,9,18,9).isEmpty(), "exclusive left neighbor");
        test(path(0,9,9,9,9).isEmpty(), "no duplicate first click");
        // Source and destination slots may have the same coordinates on distinct screens.
        var d=new TransferDrag(); d.start(OTHER,1,27,9,GRID);
        test(!d.claim(SOURCE,0) && d.claim(OTHER,0) && !d.claim(OTHER,0), "reverse source gesture");
        d.clear(); test(!d.claim(OTHER,1), "released");
        d.start(SOURCE,0,9,9,GRID);
        var stop=new ArrayList<Integer>();
        test(!d.visit(153,9,(id,x,y)->{stop.add(id);d.clear();}) && stop.size()==1,"invalidate mid-sweep");
        for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1034,-1100}) {
            d.start(SOURCE,0,9,9,GRID);
            test(!d.visit(invalid,9,(id,x,y)->{throw new AssertionError("invalid moved");}), "invalid jump");
            test(!d.claim(SOURCE,1),"invalid cancels");
        }
        d.start(SOURCE,0,Double.NaN,9,GRID); test(!d.claim(SOURCE,1),"invalid start");
    }

    private static void gates() {
        for (int button = -1; button <= 7; button++) for (SlotActionType type : SlotActionType.values()) {
            for (int mask = 0; mask < 8; mask++) {
                boolean doubled = (mask & 1) != 0, occupied = (mask & 2) != 0, shift = (mask & 4) != 0;
                boolean expected = (button == 0 || button == 1) && !doubled && (
                        shift && type == SlotActionType.QUICK_MOVE || !shift && !occupied && type == SlotActionType.PICKUP);
                test(InventoryHelper.allowsPress(button, doubled, type, occupied, shift) == expected, "button/type/cursor start");
            }
        }
        for (int index = -1; index <= 41; index++) {
            boolean storage = index >= 0 && index < 36;
            test(InventoryHelper.playerArea(index, true) == (!storage ? -1 : index < 9 ? 1 : 0), "E source area");
            test(InventoryHelper.playerArea(index, false) == (storage ? 0 : -1), "chest source area");
        }
        Object[] refs={new String("screen"),new String("handler"),new String("player"),new String("world")};
        var a=new TransferDrag.Frame(refs[0],refs[1],refs[2],refs[3],14,15,320,240);
        test(a.matches(new TransferDrag.Frame(refs[0],refs[1],refs[2],refs[3],14,15,320,240)),"same frame");
        for(int n=0;n<8;n++) {
            var r=Arrays.copyOf(refs,4);
            if(n<4) r[n]=new String(r[n].toString()); // equal() is deliberately not enough.
            var b=new TransferDrag.Frame(r[0],r[1],r[2],r[3],n==4?15:14,n==5?16:15,n==6?321:320,n==7?241:240);
            test(!a.matches(b),"screen/handler/player/world/recipe layout/resize "+n);
        }
        test(!a.matches(null),"closed");
    }

    public static void main(String[] args) {
        linesAndEdges(); gates();
        System.out.println("InventoryHelperCheck PASS: "+assertions+" assertions; 106 straight paths, fast diagonals,"
                +" half-open borders, return, reverse, cursor jump, frame identity/resize.");
    }
}
