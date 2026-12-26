package com.he.vantuz.statistics;

import com.he.vantuz.gui.statistics.CenterData;
import com.he.vantuz.gui.statistics.CenterData.Snapshot;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Client-thread scheduler. One owner generation has at most one scan and one merge pending.
 * Each job only sees immutable snapshots. Only the client thread can publish its result. */
final class AccountViews {
    private static final long SCAN_MS=60_000, MERGE_MS=250;
    private static final AccountCatalog FAILED=new AccountCatalog(List.of(),Map.of(),true);
    private final Path directory;
    private final Executor io;
    private volatile long generation;
    private long revision, scannedAt=Long.MIN_VALUE, mergedAt=Long.MIN_VALUE;
    private String owner="";
    private Snapshot fallback, submitted;
    private AccountCatalog catalog, submittedCatalog;
    private boolean submittedPartial;
    private CompletableFuture<AccountCatalog> scan;
    private CompletableFuture<Result> merge;
    record Result(Snapshot snapshot,Map<String,Long> inactivePlay) {}
    private Result unavailable;
    private volatile Result shown;

    AccountViews(Path directory,Executor io) {
        this.directory=directory.toAbsolutePath().normalize();
        this.io=io;
        select("","");
    }

    void select(String id,String name) {
        generation++;
        owner=id;
        fallback=new Snapshot(id,name,false,++revision,List.of(),List.of(),List.of(),Map.of(),null);
        unavailable=new Result(CenterData.aggregate(List.of(),fallback,revision,true),Map.of());
        shown=unavailable;
        // Dropped completions never publish, even if an old and new generation share an id (A/B/A).
        scan=null; merge=null; catalog=null; submitted=null; submittedCatalog=null;
        scannedAt=mergedAt=Long.MIN_VALUE;
    }

    Result result() { return shown; }

    private static boolean due(long now,long last,long interval) {
        return last==Long.MIN_VALUE || now<last || now-last>=interval;
    }

    void update(Snapshot active,boolean recovered,long now) {
        if(owner.isEmpty())return;
        if(active==null || !owner.equals(active.accountId()))active=fallback;
        if(scan!=null && scan.isDone()) {
            try {catalog=scan.getNow(FAILED);}
            catch(RuntimeException failure) {catalog=FAILED;}
            scan=null;
        }
        if(scan==null && due(now,scannedAt,SCAN_MS)) {
            long token=generation;
            String selected=owner;
            scan=CompletableFuture.supplyAsync(()->generation==token
                    ?AccountCatalog.read(directory,selected,()->generation==token):FAILED,io);
            scannedAt=now;
        }
        if(merge!=null && merge.isDone()) {
            try {
                Result next=merge.getNow(null);
                if(next!=null && submittedCatalog==catalog)shown=next;
            } catch(RuntimeException failed) {
                shown=unavailable;
                submitted=null; // permit a retry, but keep the failed view unavailable
            }
            merge=null;
        }
        boolean partial=recovered || !active.available() || catalog==null || catalog.incomplete();
        if(catalog==null || merge!=null || !due(now,mergedAt,MERGE_MS)
                || (active==submitted && catalog==submittedCatalog && partial==submittedPartial))return;
        long token=generation, version=++revision;
        Snapshot live=active;
        AccountCatalog disk=catalog;
        submitted=live; submittedCatalog=disk; submittedPartial=partial; mergedAt=now;
        merge=CompletableFuture.supplyAsync(()->generation!=token?null:
                new Result(CenterData.aggregate(disk.accounts(),live,version,partial),disk.playMillis()),io);
    }
}
