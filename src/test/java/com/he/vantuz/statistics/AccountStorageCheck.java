package com.he.vantuz.statistics;

import com.he.vantuz.gui.statistics.CenterData.Snapshot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** Deterministic isolated directory and manual ordered I/O queue. Never opens a real profile. */
public final class AccountStorageCheck {
    private static final String A=id(1),B=id(2);
    private static final long NOW=1704067200000L;
    private static int checks;
    private static String id(int n){return new UUID(0,n).toString();}
    private static void must(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    private static StatisticsLedger ledger(String owner,int clicks) {
        var ledger=new StatisticsLedger(owner,ZoneOffset.UTC);
        ledger.enter("fixture");
        ledger.play(clicks*1000L);
        for(int i=1;i<=clicks;i++)ledger.click(ledger.generation(),i,NOW+i,false,false);
        return ledger;
    }
    private static void write(Path path,StatisticsLedger value) throws IOException {
        var store=new StatisticsStore(path,value.account()); store.load();store.save(value.book());
    }
    private static void run(ArrayDeque<Runnable> jobs){while(!jobs.isEmpty())jobs.removeFirst().run();}
    private static AccountCatalog read(Path dir,String active){return AccountCatalog.read(dir,active,()->true);}
    private static Map<String,String> digests(Path dir) throws Exception {
        Map<String,String> hashes=new TreeMap<>();
        try(var stream=Files.list(dir)){
            for(Path path:stream.toList())if(Files.isRegularFile(path,java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                hashes.put(path.getFileName().toString(),HexFormat.of().formatHex(
                        MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))));
            }
        }
        return hashes;
    }
    private static void discovery(Path root) throws Exception {
        Path dir=root.resolve("mixed");
        must(read(dir,A).accounts().isEmpty() && !Files.exists(dir),"empty read creates nothing");
        write(dir,ledger(A,10));
        must(read(dir,A).accounts().isEmpty(),"active disk is always excluded");
        var lone=read(dir,"");
        must(lone.accounts().size()==1 && !lone.incomplete(),"primary and backup counted exactly once");
        for(int i=2;i<=12;i++)write(dir,ledger(id(i),i));
        Files.writeString(dir.resolve(id(77)+".lck"),"fixture");
        Files.writeString(dir.resolve(id(78)+"-tmp.part"),"fixture");
        Files.writeString(dir.resolve("other.stats"),"fixture");
        Map<String,String> initial=digests(dir);
        var twelve=read(dir,"");
        must(twelve.accounts().size()==12 && !twelve.incomplete(),"12 valid and no sidecars");
        must(twelve.playMillis().get("")==87000 && twelve.playMillis().get("fixture")==87000,"play by separate keys");
        must(digests(dir).equals(initial),"read-only, SHA-256 for all source files");
        var store=new StatisticsStore(dir,B);
        var book=store.loadReadOnly(new StatisticsStore.ReadBudget(Long.MAX_VALUE));
        boolean denied=false;
        try {store.save(book);}catch(IOException expected){denied=true;}
        must(denied,"read-only instance cannot write");
        Files.delete(dir.resolve(B+".stats"));
        var onlyBak=read(dir,A);
        must(onlyBak.accounts().size()==11 && onlyBak.incomplete(),"backup-only recovered once and marked");
        Files.write(dir.resolve(B+".stats"),new byte[]{0});
        var fallback=read(dir,A);
        must(fallback.accounts().size()==11 && fallback.incomplete(),"bad checksum fallback");
        Files.write(dir.resolve(B+".bak"),new byte[]{1});
        // The entire scan budget, not only successful decoded books, includes invalid reads and backups.
        var budget=new StatisticsStore.ReadBudget(4);
        var capped=AccountCatalog.read(dir,A,()->true,budget);
        must(capped.accounts().isEmpty() && capped.incomplete() && budget.exhausted(),"bad primary + bad backup charged");
        var corrupt=read(dir,A);
        must(corrupt.accounts().size()==10 && corrupt.incomplete(),"unreadable owner isolated");
        Path external=root.resolve("external-fixture");
        Files.move(dir.resolve(id(3)+".stats"),external);
        Files.createLink(dir.resolve(id(3)+".stats"),external);
        var linked=read(dir,A);
        must(linked.accounts().size()==9 && linked.incomplete(),"hard link excluded");
        var after=digests(dir);
        for(int i=4;i<=12;i++)for(String ext:new String[]{".stats",".bak"})
            must(initial.get(id(i)+ext).equals(after.get(id(i)+ext)),"unchanged healthy inactive");
    }
    private static void oversized(Path root) throws Exception {
        Path dir=root.resolve("oversized");
        write(dir,ledger(A,10));write(dir,ledger(B,5));
        Path primary=dir.resolve(B+".stats"), backup=dir.resolve(B+".bak");
        byte[] original=Files.readAllBytes(primary);
        byte[] backupBytes=Files.readAllBytes(backup);
        try(var channel=java.nio.channels.FileChannel.open(primary,java.nio.file.StandardOpenOption.WRITE)) {
            channel.position(32L*1024*1024);
            channel.write(java.nio.ByteBuffer.wrap(new byte[]{0}));
        }
        var before=digests(dir);
        var recovered=read(dir,A);
        must(recovered.accounts().size()==1 && recovered.incomplete()
                && recovered.accounts().getFirst().lifetime().get("").manualClicks()==5,
                "ordinary oversized primary recovered from valid backup");
        must(digests(dir).equals(before),"oversized primary and backup byte-identical after recovery");
        boolean failed=false;
        try{new StatisticsStore(dir,B).load();}catch(IOException expected){failed=true;}
        must(failed,"oversized active primary still fails instead of enabling a writer");
        var budget=new StatisticsStore.ReadBudget(backupBytes.length);
        var capped=AccountCatalog.read(dir,A,()->true,budget);
        must(capped.accounts().isEmpty() && capped.incomplete() && budget.exhausted(),
                "oversized primary does not bypass backup budget");
        Files.delete(backup);
        must(read(dir,A).accounts().isEmpty() && read(dir,A).incomplete(),"oversized primary without backup unavailable");
        Files.write(backup,backupBytes);
        Path linkTarget=root.resolve("oversized-external");
        Files.move(primary,linkTarget);
        Files.createLink(primary,linkTarget);
        must(read(dir,A).accounts().isEmpty() && read(dir,A).incomplete(),"linked oversized primary must not fall back");
        Files.delete(primary);
        Files.write(primary,Files.readAllBytes(dir.resolve(A+".stats")));
        must(read(dir,A).accounts().isEmpty() && read(dir,A).incomplete(),"foreign owner primary must not fall back");
        java.nio.ByteBuffer.wrap(original).putInt(4,Integer.MAX_VALUE);
        Files.write(primary,original);
        must(read(dir,A).accounts().isEmpty() && read(dir,A).incomplete(),"newer schema primary must not fall back");
    }
    private static void linkedActive(Path root) throws Exception {
        Path dir=root.resolve("linked-active");
        write(dir,ledger(A,10));
        var before=digests(dir);
        Path primary=dir.resolve(A+".stats"), backup=dir.resolve(A+".bak"), lock=dir.resolve(A+".lck");
        var writer=new StatisticsStore(dir,A);var loaded=writer.load();
        must(loaded.account().equals(A),"regular active profile readable");
        Path external=root.resolve("active-external");
        Files.move(primary,external); Files.createLink(primary,external);
        must(loadFails(dir,A),"active hardlinked primary with matching UUID refused");
        boolean denied=false;
        try{writer.save(ledger(A,11).book());}catch(IOException expected){denied=true;}
        must(denied && digests(dir).equals(before),"linked active primary cannot change primary or backup");
        Files.delete(primary);Files.move(external,primary);
        Files.move(backup,external);Files.createLink(backup,external);
        must(loadFails(dir,A),"active linked backup destination refused");
        denied=false;
        try{writer.save(ledger(A,11).book());}catch(IOException expected){denied=true;}
        must(denied && digests(dir).equals(before),"linked active backup cannot be replaced");
        Files.delete(backup);Files.move(external,backup);
        Files.move(lock,external);Files.createLink(lock,external);
        must(loadFails(dir,A),"active linked lock refused");
        denied=false;
        try{writer.save(ledger(A,11).book());}catch(IOException expected){denied=true;}
        must(denied && digests(dir).equals(before),"linked active lock cannot enable writer");
        Files.delete(lock);Files.move(external,lock);
        writer.save(ledger(A,12).book());
        must(!digests(dir).get(A+".stats").equals(before.get(A+".stats")) &&
                !loadFails(dir,A),"ordinary active writer still saves and loads");
    }
    private static boolean loadFails(Path dir,String owner) {
        try{new StatisticsStore(dir,owner).load();return false;}catch(IOException expected){return true;}
    }
    private static Snapshot settle(AccountViews views,Snapshot active,long now,ArrayDeque<Runnable> jobs){
        // Only completed futures are observed; no simulated waiting, game ticks or sleeping.
        for(int i=0;i<4;i++){views.update(active,false,now);run(jobs);}
        return views.result().snapshot();
    }
    private static void switches(Path root) throws Exception {
        Path dir=root.resolve("swaps");
        var diskA=ledger(A,1);write(dir,diskA);write(dir,ledger(B,5));
        String oldB=digests(dir).get(B+".stats");
        var q=new ArrayDeque<Runnable>();
        var views=new AccountViews(dir,q::addLast);
        var writer=new StatisticsFiles(dir,A,q::addLast,e->{throw new AssertionError(e);});
        run(q);var activeA=new StatisticsLedger(A,ZoneOffset.UTC,writer.take());
        activeA.enter("fixture");
        activeA.click(activeA.generation(),1,NOW+100,false,false);
        views.select(A,"A");
        var first=settle(views,activeA.snapshot("A"),0,q);
        must(first.accountCount()==2 && first.lifetime().get("").manualClicks()==7,"use newer live A, no duplicate disk A");
        for(int i=0;i<1000;i++)views.update(activeA.snapshot("A"),false,1+i);
        must(q.isEmpty(),"no work for unchanged snapshots between scans");
        writer.offer(activeA.book()); // not drained yet
        views.select(B,"B");
        views.update(null,false,1000);  // enqueue old generation's disk scan
        views.select(A,"A");
        must(!views.result().snapshot().available() && views.result().snapshot().allAccounts()
                && views.result().snapshot().incomplete(),"A/B/A immediately invalidates shown view, loading not zero");
        var reader=new StatisticsFiles(dir,A,q::addLast,e->{throw new AssertionError(e);});
        views.update(null,false,1001); // queued after flush, regardless of out-of-context jobs
        run(q);
        var returned=new StatisticsLedger(A,ZoneOffset.UTC,reader.take());
        var second=settle(views,returned.snapshot("A"),2000,q);
        must(second.available() && second.accountId().equals(A) && second.accountCount()==2 &&
                second.lifetime().get("").manualClicks()==7,"queued flush and stale scan across A/B/A");
        must(oldB.equals(digests(dir).get(B+".stats")),"SHA-256: inactive owner untouched by A flush");
        write(dir,ledger(id(3),3));
        var refreshed=settle(views,returned.snapshot("A"),62000,q);
        must(refreshed.accountCount()==3 && refreshed.lifetime().get("").manualClicks()==10,"periodic pickup");
        // Complete an old A-read; queue its merge; select B then A before that merge executes.
        views.select(A,"A"); views.update(returned.snapshot("A"),false,63000); run(q);
        views.update(returned.snapshot("A"),false,63000); must(!q.isEmpty(),"old merge pending");
        views.select(B,"B"); views.select(A,"A"); run(q);
        must(!views.result().snapshot().available(),"obsolete completed merge cannot publish");
        // On B the collector gets a separate writer/ledger. Record one fight and check exact bytes of A.
        var beforeB=digests(dir);
        var writerB=new StatisticsFiles(dir,B,q::addLast,e->{throw new AssertionError(e);});
        run(q);var activeB=new StatisticsLedger(B,ZoneOffset.UTC,writerB.take());
        activeB.enter("fixture");must(activeB.begin(NOW),"B starts own fight");
        activeB.impact(activeB.generation(),1,NOW+1,id(42),"Peer",true,true,true,2);
        must(activeB.stop(NOW+2,"test")!=null,"B records one completed fight");
        writerB.offer(activeB.book());run(q);
        var afterB=digests(dir);
        must(beforeB.get(A+".stats").equals(afterB.get(A+".stats")) &&
                beforeB.get(A+".bak").equals(afterB.get(A+".bak")) && !beforeB.get(B+".stats").equals(afterB.get(B+".stats")),
                "write after switch only touches B");
        var restart=new AccountViews(dir,q::addLast);restart.select(A,"A");
        must(settle(restart,returned.snapshot("A"),63000,q).lifetime().get("").manualClicks()==10,"restart");
        Files.write(dir.resolve(id(4)+".stats"),new byte[]{1,2,3});
        var failed=new StatisticsFiles(dir,id(4),q::addLast,e->{throw new AssertionError(e);});run(q);
        boolean unavailable=false;try{failed.take();}catch(RuntimeException expected){unavailable=true;}
        must(unavailable,"failed active load does not become an empty writable ledger");
        var missing=new AccountViews(dir,q::addLast);missing.select(id(4),"");
        var partial=settle(missing,null,64000,q);
        must(partial.available() && partial.incomplete() && partial.accountCount()==3 &&
                partial.accountId().equals(id(4)),"active unavailable, healthy others survive");
    }
    public static void main(String[] args) throws Exception {
        Path temp=Files.createTempDirectory("vantuz-statistics-synthetic-");
        try {discovery(temp);oversized(temp);linkedActive(temp);switches(temp);} finally {
            try(var entries=Files.walk(temp)){
                for(Path p:entries.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);
            }
        }
        System.out.println("PASS AccountStorageCheck: "+checks+" assertions");
    }
}
