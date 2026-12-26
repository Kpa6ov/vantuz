package com.he.vantuz.module.combat;

import java.util.ArrayList;
import java.util.List;

public final class SemiDiagnosticsCheck {
    private static int assertions;
    private static void check(boolean ok,String name){ assertions++; if(!ok) throw new AssertionError(name); }
    private static final class Fixture {
        long seq, ns; final Object keep = new Object();
        final List<String> log=new ArrayList<>();
        final SemiDiagnostics d=new SemiDiagnostics(7,()->++seq,()->ns,log::add);
        void begin(long p){d.click(p,Long.toString(p));d.spawn(p,(int)p+80);}
        void request(long p){d.request(p,Long.toString(p),keep,(int)p+80);}
        void step(SemiDiagnostics.Seen state){ns+=50_000_000L;d.nextTick();d.advance((o,id,p)->{check(o==keep,"identity");return state;});}
        void counts(int req,int rm,int rp,int u,int c,int open){
            var expected="requests="+req+" removed="+rm+" replaced="+rp+" unconfirmed="+u+" cancelled="+c+" open="+open;
            check(expected.equals(d.counts()),d.counts()+" != "+expected);
            check(req==rm+rp+u+c+open,"conservation");
        }
        long find(String s){ return log.stream().filter(x->x.contains(s)).count(); }
    }
    public static void main(String[] args) {
        for(var state:SemiDiagnostics.Seen.values()){
            for(int last:new int[]{1,4,19,20}){
                var f=new Fixture(); f.begin(5);f.request(5);f.counts(1,0,0,0,0,1);
                for(int i=1;i<last;i++){f.step(SemiDiagnostics.Seen.SAME); f.counts(1,0,0,0,0,1);}
                f.step(state);int remain=state==SemiDiagnostics.Seen.SAME && last<20?1:0;
                f.counts(1,state==SemiDiagnostics.Seen.REMOVED?1:0,state==SemiDiagnostics.Seen.REPLACED||state==SemiDiagnostics.Seen.REUSED?1:0,
                    state==SemiDiagnostics.Seen.SAME && remain==0?1:0,
                    state==SemiDiagnostics.Seen.UNKNOWN||state==SemiDiagnostics.Seen.UNLOADED?1:0,remain);
                if(remain==0)check(f.find("requestTicks="+last+" requestMs="+last*50)==1,"one terminal duration");
                f.d.close("disconnect");check(f.find("requestTicks=")==1,"no duplicate close");
                f.step(SemiDiagnostics.Seen.REMOVED);check(f.find("requestTicks=")==1,"no late duplicate");
            }
        }
        var same=new Fixture();same.begin(1);same.begin(1);same.request(1);same.begin(1);same.request(1);
        same.counts(2,0,0,0,0,2);same.step(SemiDiagnostics.Seen.REMOVED);same.counts(2,2,0,0,0,0);
        check(same.find("new click at position")==1,"supersede pre only");
        var dry=new Fixture();dry.begin(9);dry.d.skip(9,"DryRun");dry.d.click(10,"x");dry.d.skip(10,"spawn timeout");dry.counts(0,0,0,0,0,0);
        var w=new Fixture();w.begin(1);w.d.waiting(1,"reach");w.d.waiting(1,"reach");w.d.waiting(1,"age");
        check(w.find("pre-request waiting: reach")==1 && w.find("pre-request waiting: age")==1,"dedup");
        var caps=new Fixture();
        for(int i=0;i<80;i++){caps.begin(i);caps.request(i);caps.counts(i+1,0,0,0,Math.max(0,i+1-32),Math.min(32,i+1));}
        caps.d.close("disabled");caps.counts(80,0,0,0,80,0);check(caps.find("requestTicks=")==80,"bounded exact-once");
        var adopt=new Fixture();adopt.d.adopt(1,"x",7);adopt.d.adopt(1,"x",7);check(adopt.find("spawn observed")==0,"no invented spawn");check(adopt.find("already bound; spawn unobserved")==1,"known binding");
        System.out.println("SemiDiagnosticsCheck PASS: "+assertions+" assertions; 24 observation matrices, exact durations, no duplicate finals, capacity, replay, dry-run, click/spawn gap.");
    }
}
