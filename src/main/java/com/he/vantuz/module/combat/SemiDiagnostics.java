package com.he.vantuz.module.combat;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

// Diagnostic-only client ledger. Never exposes a decision to the action loop.
// One instance per observed (world object, player object, settings) scope.
final class SemiDiagnostics {
    static final int WINDOW = 20, MAX_OPEN = 32, MAX_PRE = 8;
    enum Seen { SAME, REMOVED, REPLACED, REUSED, UNLOADED, UNKNOWN }
    interface Probe { Seen sample(Object original, int id, long pos); }

    private static final class Row {
        final long seq, pos, start, ns;
        final String xyz;
        int eid = -1;
        long sent, sentNs;
        WeakReference<Object> entity;
        String lastWait;
        Row(long n, long pos, String xyz, long t, long ns) {
            this.seq=n; this.pos=pos; this.xyz=xyz; this.start=t; this.ns=ns;
        }
    }
    private final long scope;
    private final Consumer<String> log;
    private final LongSupplier nanos, serial;
    private final LinkedHashMap<Long,Row> before = new LinkedHashMap<>();
    private final ArrayList<Row> after = new ArrayList<>();
    private long tick, requested, removed, replaced, unconfirmed, cancelled;
    SemiDiagnostics(long scope, LongSupplier serial, LongSupplier nanos, Consumer<String> log) {
        this.scope=scope; this.serial=serial; this.nanos=nanos; this.log=log;
    }
    private void emit(Row r,String msg,long now) {
        log.accept(msg+" scope="+scope+" placement="+r.seq+" pos="+r.xyz+" entity="+r.eid
                +" ticks="+(tick-r.start)+" ms="+((now-r.ns)/1_000_000L));
    }
    boolean tracking(long pos) { return before.containsKey(pos); }
    void click(long pos,String xyz) { begin(pos,xyz,"click accepted locally"); }
    private Row begin(long pos,String xyz,String event) {
        skip(pos,"new click at position");
        if(before.size()>=MAX_PRE) skip(before.firstEntry().getKey(),"pending capacity");
        long now=nanos.getAsLong(); var r=new Row(serial.getAsLong(),pos,xyz,tick,now);
        before.put(pos,r); emit(r,event,now); return r;
    }
    void adopt(long pos,String xyz,int id) {
        if(before.containsKey(pos)) return;
        var r=begin(pos,xyz,"tracking began mid-placement; click unobserved");
        if(id!=-1){ r.eid=id; emit(r,"already bound; spawn unobserved",nanos.getAsLong()); }
    }
    void spawn(long pos,int id) {
        var r=before.get(pos); if(r!=null){ r.eid=id; emit(r,"spawn observed",nanos.getAsLong()); }
    }
    void waiting(long pos,String reason) {
        var r=before.get(pos);
        if(r!=null && !reason.equals(r.lastWait)) {
            r.lastWait=reason; emit(r,"pre-request waiting: "+reason,nanos.getAsLong());
        }
    }
    void skip(long pos,String why) {
        var r=before.remove(pos); if(r!=null)emit(r,"pre-request skipped: "+why,nanos.getAsLong());
    }
    void request(long pos,String xyz,Object original,int id) {
        var r=before.remove(pos);
        if(r==null){ adopt(pos,xyz,id); r=before.remove(pos); }
        long now=nanos.getAsLong();
        if(after.size()>=MAX_OPEN) finish(after.removeFirst(),"observation cancelled","capacity",now);
        r.eid=id; r.entity=new WeakReference<>(original); r.sent=tick; r.sentNs=now;
        requested++; after.add(r); emit(r,"break requested "+counts(),now);
    }
    void nextTick() { tick++; }
    void advance(Probe probe) {
        for(int i=0;i<after.size();) {
            var r=after.get(i); var e=r.entity.get(); Seen s=probe.sample(e,r.eid,r.pos);
            if(s==Seen.SAME && tick-r.sent<WINDOW){ i++; continue; }
            after.remove(i);
            switch(s) {
                case SAME -> finish(r,"break unconfirmed","window elapsed",nanos.getAsLong());
                case REMOVED -> finish(r,"entity removed","client disappearance; cause unknown",nanos.getAsLong());
                case REPLACED -> finish(r,"entity replaced","different crystal at observed position",nanos.getAsLong());
                case REUSED -> finish(r,"entity replaced","runtime ID assigned to another instance; position not inferred",nanos.getAsLong());
                case UNLOADED -> finish(r,"observation cancelled","chunk unavailable",nanos.getAsLong());
                case UNKNOWN -> finish(r,"observation cancelled","unknown",nanos.getAsLong());
            }
        }
    }
    void close(String why) {
        while(!before.isEmpty()) skip(before.firstEntry().getKey(),why);
        while(!after.isEmpty()) finish(after.removeFirst(),"observation cancelled",why,nanos.getAsLong());
        log.accept("scope="+scope+" session summary "+counts());
    }
    private void finish(Row r,String event,String why,long now) {
        switch(event) {
            case "entity removed" -> removed++;
            case "entity replaced" -> replaced++;
            case "break unconfirmed" -> unconfirmed++;
            default -> cancelled++;
        }
        emit(r,event+" reason="+why+" requestTicks="+(tick-r.sent)+" requestMs="
                +((now-r.sentNs)/1_000_000L)+" "+counts(),now);
    }
    String counts() {
        return "requests="+requested+" removed="+removed+" replaced="+replaced+" unconfirmed="+unconfirmed
                +" cancelled="+cancelled+" open="+after.size();
    }
}
