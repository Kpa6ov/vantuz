package com.he.vantuz.gui.statistics;

import java.util.Objects;
import static com.he.vantuz.gui.statistics.LiquidDataLayout.*;

public final class LiquidDataPagesCheck {
    private static int checks;
    private static void eq(Object a,Object b){checks++;if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
    public static void main(String[] args) {
        for(float scale:new float[]{.35f,.501f,.633f,.875f,1f})for(int offset:new int[]{0,15,37}){
            for(int i=0;i<6;i++) {
                var cell=rect(offset,offset,scale,gridX(i),199+(i/3)*105,296,89);
                eq(cell.contains(cell.x(),cell.y()),true);
                eq(cell.contains(cell.x()+cell.w(),cell.y()),false);
                eq(cell.contains(cell.x(),cell.y()+cell.h()),false);
                var tile=rect(offset,offset,scale,gridX(i),144,296,173);
                eq(tile.contains(cell.x()+1,tile.y()+1),true);
                if(i%3<2)eq(cell.x()+cell.w()<rect(offset,offset,scale,gridX(i+1),199,296,89).x(),true);
            }
        }
        eq(percent(winShare(62,25)),"71,26%");eq(percent(winShare(0,0)),"—");eq(percent(winShare(0,1)),"0,00%");
        eq(percent(winShare(1,0)),"100,00%");eq(percent(winShare(-1,37)),"—");eq(percent(winShare(2,-1)),"—");
        eq(percent(winShare(Long.MAX_VALUE,Long.MAX_VALUE)),"50,00%");
        var c=new CenterData.Counts(53,41,62,25,44,1,1,0,1,0,1,0,0,131,0,0,0,0,0,0,0,0,0,0);
        long[] order={131,62,25,44,53,41};
        for(int i=0;i<6;i++){eq(count(null,i),-1L);eq(count(c,i),order[i]);}
        for(int sw:new int[]{1,17,300,1920})for(int sh:new int[]{1,77,144,1080})for(int[] target:new int[][]{{296,173},{156,86},{37,24}}){
            int[] p=crop(sw,sh,target[0],target[1]);
            eq(p[0]>=0&&p[1]>=0&&p[2]>0&&p[3]>0&&p[0]+p[2]<=sw&&p[1]+p[3]<=sh,true);
            eq(Math.abs((sw-p[2])/2d-p[0])<=.5&&Math.abs((sh-p[3])/2d-p[1])<=.5,true);
        }
        // A hidden advanced presenter must lose its detail route even if the embedded
        // overview, not the advanced presenter, consumes the account-change notification.
        var filters=new CenterShellSelection();
        var clock=java.time.Clock.fixed(java.time.Instant.parse("2026-03-08T12:00:00Z"),java.time.ZoneOffset.UTC);
        java.util.function.BiFunction<String,Integer,CenterData.Snapshot> snap=(id,rev)->new CenterData.Snapshot(
                id,id,true,rev,java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of(),null);
        CenterData.Snapshot[] current={snap.apply("account-A",1)};
        CenterData.Source live=()->current[0];
        String[] cached={"old detail"};Runnable discard=()->cached[0]=null;
        LiquidDataPages.refreshScope(filters,live,clock,discard);eq(cached[0],null);
        cached[0]="A detail and search";
        current[0]=snap.apply("account-A",2);
        LiquidDataPages.refreshScope(filters,live,clock,discard);eq(cached[0],"A detail and search");
        current[0]=snap.apply("account-B",3);
        LiquidDataPages.refreshScope(filters,live,clock,discard);eq(cached[0],null);
        cached[0]="B detail";LiquidDataPages.choosePeriod(filters,7,discard);eq(filters.period(),7);eq(cached[0],null);
        cached[0]="B detail 7d";LiquidDataPages.choosePeriod(filters,7,discard);eq(cached[0],"B detail 7d");
        LiquidDataPages.choosePeriod(filters,30,discard);eq(filters.period(),30);eq(cached[0],null);
        System.out.println("LiquidDataPagesCheck PASS "+checks+" (bounds, unknown vs zero, sums including overflow, centered cover crops)");
    }
}
