package com.he.vantuz.statistics;

import com.he.vantuz.gui.statistics.CenterData;
import com.he.vantuz.gui.statistics.CenterData.Snapshot;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Read-only projection. Never obtains a write lock, writes a repair, or retains an active disk copy. */
record AccountCatalog(List<Snapshot> accounts, Map<String,Long> playMillis, boolean incomplete) {
    private static final int MAX_ACCOUNTS=1024, MAX_ENTRIES=65536;
    private static final long MAX_BYTES=128L*1024*1024;
    AccountCatalog {
        accounts=List.copyOf(accounts);
        playMillis=Map.copyOf(playMillis);
    }
    static AccountCatalog read(Path directory,String active,BooleanSupplier current) {
        return read(directory,active,current,new StatisticsStore.ReadBudget(MAX_BYTES));
    }
    static AccountCatalog read(Path directory,String active,BooleanSupplier current,StatisticsStore.ReadBudget budget) {
        List<Snapshot> accounts=new ArrayList<>();
        Map<String,Long> play=new HashMap<>();
        boolean partial=false;
        try {
            StatisticsStore.guardDirectory(directory);
            if(Files.notExists(directory,LinkOption.NOFOLLOW_LINKS))return new AccountCatalog(accounts,play,false);
            var ids=new TreeSet<String>();
            try(var names=Files.newDirectoryStream(directory)) {
                int entries=0;
                for(Path candidate:names) {
                    if(!current.getAsBoolean())return new AccountCatalog(List.of(),Map.of(),true);
                    if(++entries>MAX_ENTRIES){partial=true;break;}
                    String file=candidate.getFileName().toString();
                    int cut=file.lastIndexOf('.');
                    if(cut!=36 || !(file.endsWith(".stats") || file.endsWith(".bak")))continue;
                    String id=file.substring(0,cut);
                    if(id.equals(active))continue;
                    try { if(!UUID.fromString(id).toString().equals(id))continue; }
                    catch(IllegalArgumentException notAnAccount){ continue; }
                    ids.add(id);
                    if(ids.size()>MAX_ACCOUNTS){ids.pollLast();partial=true;}
                }
            }
            for(String id:ids) {
                if(budget.exhausted()){partial=true;break;}
                if(!current.getAsBoolean())return new AccountCatalog(List.of(),Map.of(),true);
                try {
                    StatisticsStore store=new StatisticsStore(directory,id);
                    var book=store.loadReadOnly(budget);
                    if(book==null){partial=true;continue;} // removed between discovery and load
                    var life=new HashMap<String,CenterData.Counts>();
                    book.totals().forEach((key,t)->life.put(key,t.counts()));
                    var snapshot=new Snapshot(id,"",true,book.revision(),
                            life.keySet().stream().filter(key->!key.isEmpty()).sorted().toList(),
                            book.history().stream().map(StatisticsLedger.Row::fight).toList(),
                            book.days().stream().map(d->new CenterData.Day(d.date(),d.server(),d.counts())).toList(),
                            life,book.boundary());
                    accounts.add(snapshot);
                    book.totals().forEach((key,t)->play.merge(key,t.playMillis(),AccountCatalog::addTime));
                    partial|=store.recovered();
                } catch(IOException | RuntimeException unavailable) {partial=true;}
            }
        } catch(IOException | DirectoryIteratorException | SecurityException unavailable) {partial=true;}
        return new AccountCatalog(accounts,play,partial);
    }
    static long addTime(long a,long b) {
        return a<0 || b<0?-1:a>Long.MAX_VALUE-b?Long.MAX_VALUE:a+b;
    }
}
