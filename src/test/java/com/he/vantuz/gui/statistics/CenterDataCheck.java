package com.he.vantuz.gui.statistics;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class CenterDataCheck {
    private static CenterData.Counts metrics(long kills,long hits,double reach,long samples) {
        return new CenterData.Counts(kills,0,1,1,0,1,hits,reach,samples,Double.NaN,0,0,4000,2,
                12,7,2,2,1,Double.NaN,0,0,0,2);
    }
    private static CenterData.Fight fight(String id,String when,String server) {
        return new CenterData.Fight(id,Instant.parse(when),1200,server,CenterData.Outcome.UNKNOWN,
                new CenterData.Side(4,Double.NaN,0,Double.NaN,-1,-1,false,false),List.of(),List.of());
    }
    private static void eq(Object a,Object b) {
        if(!a.equals(b)) throw new AssertionError(a+" != "+b);
    }
    private static CenterData.Counts scoped(long n,long best) {
        return new CenterData.Counts(n,2*n,n,0,1,best,3*n,n*(n+1d),n,2*n,n,1,1000*n,n,
                n,1,0,0,0,2*n,n,2*n,0,0);
    }
    private static void aggregateCheck() {
        var zone=ZoneId.of("UTC");
        var now=Instant.parse("2026-03-08T19:00:00Z");
        var today=now.atZone(zone).toLocalDate();
        var missing=new CenterData.Snapshot("","",false,0,List.of(),List.of(),List.of(),Map.of(),null);
        var none=CenterData.aggregate(List.of(),missing,1,false);
        eq(none.available(),false); eq(none.accountCount(),0);
        if(CenterData.select(none,0,"",now,zone).totals()!=null)throw new AssertionError("fabricated zero");
        for (int n : new int[]{1,2,12}) {
            List<CenterData.Snapshot> profiles=new ArrayList<>();
            for (int i=0;i<n;i++) {
                String owner="owner-"+i;
                var c=scoped(i+1,i%3);
                var day=today.minusDays(new int[]{0,14,45}[i%3]);
                String server=i%3==2 ? "other" : "shared";
                // Different owners intentionally have the same fight ID, timestamps and server.
                var f=fight("fight",day.atStartOfDay(zone).toInstant().toString(),server);
                profiles.add(new CenterData.Snapshot(owner,i==0?"active-name":"",true,1,List.of(server),
                        List.of(f),List.of(new CenterData.Day(day,server,c)),Map.of("",c,server,c),
                        i==2 ? today.minusDays(3) : null));
            }
            var active=profiles.getFirst();
            List<CenterData.Snapshot> disk=new ArrayList<>(profiles);
            disk.set(0,new CenterData.Snapshot(active.accountId(),"stale disk",true,999999,
                    List.of(),List.of(),List.of(),Map.of("",scoped(9999,9999)),null));
            if(n>1)disk.add(profiles.get(1));
            var all=CenterData.aggregate(disk,active,25,false);
            eq(all.accountId(),active.accountId()); eq(all.accountCount(),n); eq(all.revision(),25L);
            eq(all.allAccounts(),true); eq(all.incomplete(),false);
            eq(all.fights().size(),n);
            eq(all.fights().stream().map(CenterData.Fight::ownerId).distinct().count(),(long)n);
            for (var row:all.fights()) {
                eq(row.ownerName(),row.ownerId().equals(active.accountId()) ? "active-name" : "");
                eq(CenterData.ownerId(all,row),row.ownerId());
            }
            eq(CenterData.ownerId(active,active.fights().getFirst()),active.accountId());
            eq(CenterData.ownerId(all,active.fights().getFirst()),"");
            java.util.Collections.reverse(disk);
            eq(all,CenterData.aggregate(disk,active,25,false));

            for (int period:new int[]{7,30,0}) for(String server:List.of("","shared","other")) {
                var view=CenterData.select(all,period,server,now,zone);
                long kills=0,hits=0,samples=0,winBest=0,nFights=0;
                double sum=0;
                java.util.Set<String> keys=new java.util.HashSet<>();
                for (int i=0;i<n;i++) {
                    int daysOld=new int[]{0,14,45}[i%3];
                    String actual=i%3==2?"other":"shared";
                    if((period!=0 && daysOld>=period)||(!server.isEmpty()&&!server.equals(actual)))continue;
                    long v=i+1;
                    kills+=v; hits+=3*v; samples+=v; sum+=v*(v+1d); nFights++; winBest=Math.max(winBest,i%3);
                    keys.add(daysOld+"|"+actual);
                }
                eq((long)view.fights().size(),nFights);
                eq(view.days().size(),keys.size());
                eq(view.partial(), n>2 && !server.equals("shared"));
                if(nFights==0) {
                    if(view.totals()!=null)throw new AssertionError("missing server/period must not be a measured zero");
                } else {
                    eq(view.totals().kills(),kills); eq(view.totals().hits(),hits);
                    eq(view.totals().rangeCount(),samples); eq(view.totals().rangeSum(),sum);
                    if (period==0) eq(view.totals().bestStreak(),winBest);
                    for(int i=1;i<view.fights().size();i++) {
                        if(view.fights().get(i-1).start().isBefore(view.fights().get(i).start()))
                            throw new AssertionError("history order");
                    }
                }
            }
            var failed=new CenterData.Snapshot(active.accountId(),"",false,5,List.of(),List.of(),List.of(),Map.of(),null);
            var activeUnreadable=CenterData.aggregate(disk,failed,26,false);
            eq(activeUnreadable.accountCount(),n-1); eq(activeUnreadable.available(),n>1);
            eq(activeUnreadable.incomplete(),true);
            eq(CenterData.select(activeUnreadable,30,"",now,zone).partial(),true);
            var partial=CenterData.aggregate(disk,active,27,true);
            eq(partial.incomplete(),true);
            eq(CenterData.select(partial,7,"shared",now,zone).partial(),true);
        }
        // Unknowns in a loaded record stay unknown when another account has measured data.
        var noHits=metrics(-1,-1,Double.NaN,-1);
        var a=new CenterData.Snapshot("first","",true,1,List.of(),List.of(),List.of(),Map.of("",noHits),null);
        var b=new CenterData.Snapshot("second","",true,1,List.of(),List.of(),List.of(),Map.of("",scoped(3,2)),null);
        var merged=CenterData.aggregate(List.of(a),b,1,false).lifetime().get("");
        eq(merged.kills(),-1L); eq(merged.hits(),-1L); eq(merged.rangeCount(),-1L);
        if(!Double.isNaN(merged.rangeSum()))throw new AssertionError("unknown distance");
    }
    public static void main(String[] args) {
        aggregateCheck();
        var zone=ZoneId.of("America/New_York");
        var now=Instant.parse("2026-03-08T19:00:00Z");
        var boundary=fight("at","2026-03-02T05:00:00Z","A:25565");
        var before=fight("before","2026-03-02T04:59:59Z","A:25565");
        var future=fight("future","2026-03-09T04:00:00Z","A:25565");
        var other=fight("other","2026-03-08T05:25:00Z","B");
        var recent=fight("recent","2026-03-08T05:24:00Z","A:25565");
        var old=fight("old","2025-01-01T10:00:00Z","A:25565");
        var input=new ArrayList<>(List.of(boundary,before,future,other,recent,old));
        var days=List.of(new CenterData.Day(LocalDate.parse("2026-03-04"),"A:25565",metrics(3,14,Double.NaN,0)),
                         new CenterData.Day(LocalDate.parse("2026-03-08"),"A:25565",metrics(1,4,11.5,4)),
                         new CenterData.Day(LocalDate.parse("2026-03-08"),"B",metrics(8,40,130,40)));
        var lifetime=metrics(49,240,600,230);
        var s=new CenterData.Snapshot("x","Роберт",true,4,List.of("A:25565","B"),input,days,
                Map.of("A:25565",lifetime),LocalDate.parse("2025-01-01"));
        input.clear();
        eq(s.fights().size(),6);
        var a=CenterData.select(s,7,"A:25565",now,zone);
        eq(a.fights(),List.of(recent,boundary));
        eq(a.from(),LocalDate.parse("2026-03-02"));
        eq(a.to(),LocalDate.parse("2026-03-08"));
        eq(a.totals().rangeCount(),4L);
        eq(a.totals().rangeSum(),11.5d);
        eq(a.totals().kills(),4L);
        eq(a.partial(),false);
        var all=CenterData.select(s,0,"A:25565",now,zone);
        eq(all.totals(),lifetime);
        eq(all.partial(),true);
        eq(all.fights(),List.of(recent,boundary,before,old));
        eq(all.from(),LocalDate.parse("2025-01-01"));
        var multi=CenterData.select(s,30,"",now,zone);
        eq(multi.fights(),List.of(other,recent,boundary,before));
        eq(multi.totals().rangeSum(),141.5d);
        eq(multi.totals().rangeCount(),44L);
        var unavailable=new CenterData.Snapshot("y","Другой",false,4,List.of("A:25565"),s.fights(),s.days(),s.lifetime(),null);
        var hidden=CenterData.select(unavailable,7,"",now,zone);
        eq(hidden.fights(),List.of()); eq(hidden.days(),List.of());
        if(hidden.totals()!=null)throw new AssertionError("unavailable counters");
        CenterData.bind(()->s);
        eq(CenterData.source().snapshot(),s);
        CenterData.bind(null);
        eq(CenterData.source().snapshot().available(),false);
        System.out.println("CenterDataCheck PASS: immutable scope, origin and dates across DST, full range, coverage, weighted measurements, no unavailable rows; 0/1/2/12 owners, shared date/server, weighted sums, active dedup, collisions and partial scopes");
    }
}
