package com.he.vantuz.gui.statistics;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;

/** Immutable presentation boundary. Neither a collector nor a second persistence store. */
public final class CenterData {
    private CenterData() {}

    public enum Outcome { WIN, LOSS, UNKNOWN }
    public record Side(long hits, double rangeSum, long rangeCount, double damage, long maxCombo,
                       long totems, boolean estimatedRange, boolean estimatedDamage) {}
    public record Event(long offsetMs, String label, String side) {
        public Event { Objects.requireNonNull(label); Objects.requireNonNull(side); }
    }
    public record Opponent(String id, String name, Outcome outcome, Side side) {
        public Opponent { Objects.requireNonNull(name); Objects.requireNonNull(outcome); Objects.requireNonNull(side); }
    }
    public record Fight(String id, Instant start, long durationMs, String server, Outcome outcome,
                        Side self, List<Opponent> opponents, List<Event> events, Counts metrics,
                        String ownerId, String ownerName) {
        public Fight {
            Objects.requireNonNull(id); Objects.requireNonNull(start); Objects.requireNonNull(server);
            Objects.requireNonNull(outcome); Objects.requireNonNull(self);
            opponents = List.copyOf(opponents); events = List.copyOf(events);
            Objects.requireNonNull(ownerId); Objects.requireNonNull(ownerName);
        }
        // The per-account store does not encode presentation metadata.
        public Fight(String id, Instant start, long durationMs, String server, Outcome outcome,
                     Side self, List<Opponent> opponents, List<Event> events, Counts metrics) {
            this(id,start,durationMs,server,outcome,self,opponents,events,metrics,"","");
        }
        public Fight(String id, Instant start, long durationMs, String server, Outcome outcome,
                     Side self, List<Opponent> opponents, List<Event> events) {
            this(id, start, durationMs, server, outcome, self, opponents, events, null);
        }
    }

    /** -1 denotes an unavailable integer and NaN an unavailable measured sum. */
    public record Counts(long kills, long deaths, long wins, long losses, long unknown, long bestStreak,
                         long hits, double rangeSum, long rangeCount, double damage, long damageSamples,
                         long totems, long fightMillis, long fightCount, long manualClicks, long manualHits,
                         long noMiss, long fullCharge, long both, double receivedDamage,
                         long receivedDamageSamples, long receivedHits, long enemyTotems, long manualMisses) {
        Counts plus(Counts b) { return combine(b,-1); }
        private Counts acrossOwners(Counts b) {
            long best = bestStreak < 0 || b.bestStreak < 0 ? -1 : Math.max(bestStreak,b.bestStreak);
            return combine(b,best);
        }
        private Counts combine(Counts b,long best) {
            return new Counts(sum(kills,b.kills),sum(deaths,b.deaths),sum(wins,b.wins),sum(losses,b.losses),
                sum(unknown,b.unknown),best,sum(hits,b.hits),sum(measured(rangeSum,rangeCount),measured(b.rangeSum,b.rangeCount)),sum(rangeCount,b.rangeCount),
                sum(measured(damage,damageSamples),measured(b.damage,b.damageSamples)),sum(damageSamples,b.damageSamples),sum(totems,b.totems),
                sum(fightMillis,b.fightMillis),sum(fightCount,b.fightCount),sum(manualClicks,b.manualClicks),
                sum(manualHits,b.manualHits),sum(noMiss,b.noMiss),sum(fullCharge,b.fullCharge),sum(both,b.both),
                sum(measured(receivedDamage,receivedDamageSamples),measured(b.receivedDamage,b.receivedDamageSamples)),sum(receivedDamageSamples,b.receivedDamageSamples),
                sum(receivedHits,b.receivedHits),sum(enemyTotems,b.enemyTotems),sum(manualMisses,b.manualMisses));
        }
        private static double measured(double v,long samples) { return samples==0?0:v; }
        private static long sum(long a,long b) {
            if (a < 0 || b < 0) return -1;
            return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
        }
        private static double sum(double a,double b) {
            double c=a+b;
            return a>=0 && b>=0 && Double.isFinite(c) ? c : Double.NaN;
        }
    }
    public record Day(LocalDate date, String server, Counts counts) {
        public Day { Objects.requireNonNull(date); Objects.requireNonNull(server); Objects.requireNonNull(counts); }
    }

    /** Missing or unreadable owners are not represented by fictitious zero-valued ledgers. */
    public record Coverage(int accountCount, boolean incomplete, boolean allAccounts,
                           Map<String,LocalDate> serverBoundaries) {
        public Coverage {
            if (accountCount < 0) throw new IllegalArgumentException("negative account count");
            serverBoundaries=Map.copyOf(serverBoundaries);
        }
    }

    /**
     * Days must be partitioned by requested zone and original server, without a synthetic all-server day.
     * Lifetime totals use exact original-server keys; empty key means the account-wide totals.
     * retainedFrom is a known truncation boundary, not the date of the first observation.
     */
    public record Snapshot(String accountId, String accountName, boolean available, long revision,
                           List<String> servers, List<Fight> fights, List<Day> days,
                           Map<String, Counts> lifetime, LocalDate retainedFrom, Coverage coverage) {
        public Snapshot(String accountId, String accountName, boolean available, long revision,
                        List<String> servers, List<Fight> fights, List<Day> days,
                        Map<String,Counts> lifetime, LocalDate retainedFrom) {
            this(accountId,accountName,available,revision,servers,fights,days,lifetime,retainedFrom,
                    new Coverage(available?1:0,false,false,Map.of()));
        }
        public int accountCount() { return coverage.accountCount(); }
        public boolean incomplete() { return coverage.incomplete(); }
        public boolean allAccounts() { return coverage.allAccounts(); }
        /** Earliest date for which every included owner on this server retains full coverage. */
        public LocalDate retainedFrom(String server) {
            return allAccounts() && !server.isEmpty() ? coverage.serverBoundaries().get(server) : retainedFrom;
        }
        public Snapshot {
            Objects.requireNonNull(coverage);
            Objects.requireNonNull(accountId); Objects.requireNonNull(accountName);
            servers=List.copyOf(servers); fights=List.copyOf(fights); days=List.copyOf(days);
            lifetime=Map.copyOf(lifetime);
        }
    }
    public record View(Snapshot snapshot, List<Fight> fights, List<Day> days, Counts totals,
                       LocalDate from, LocalDate to, ZoneId zone, String server, int periodDays, boolean partial) {
        public View {
            Objects.requireNonNull(snapshot); Objects.requireNonNull(from); Objects.requireNonNull(to);
            Objects.requireNonNull(zone); Objects.requireNonNull(server);
            fights=List.copyOf(fights); days=List.copyOf(days);
        }
    }
    public record Settings(int mode,int timeout,boolean notifyResult,boolean history) {
        public Settings { if (mode<0 || mode>2 || timeout<5 || timeout>90) throw new IllegalArgumentException(); }
        public static Settings defaults() { return new Settings(1,30,true,true); }
    }
    public record Style(boolean swapped,int selfColor,int opponentColor,int totemColor) {}
    public interface Source {
        Snapshot snapshot();
        default long sessionEpoch() { return 0L; }
        default Style style() { return new Style(false,0xff6ba5ff,0xffff6d8a,0xffe7b45a); }
        default Settings settings() { return null; }
        default boolean settings(Settings value) { return false; }
    }

    private static final Snapshot EMPTY = new Snapshot("","",false,0,List.of(),List.of(),List.of(),Map.of(),null);
    private static final Source UNAVAILABLE = () -> EMPTY;
    private static volatile Source source=UNAVAILABLE;
    public static Source source() { return source; }
    /** Provider owned by the shared statistics subsystem; unavailable is fail-closed. */
    public static void bind(Source provider) { source=provider==null?UNAVAILABLE:provider; }

    /** Legacy single-account rows have no embedded owner. Never guess for an unowned aggregate row. */
    public static String ownerId(Snapshot source,Fight fight) {
        return !fight.ownerId().isEmpty() || source.allAccounts() ? fight.ownerId() : source.accountId();
    }

    private static final Comparator<Fight> HISTORY_ORDER = Comparator.comparing(Fight::start)
            .reversed().thenComparing(Fight::ownerId).thenComparing(Fight::id);
    private record DayKey(LocalDate date,String server) {}

    /** Pure merge: inactive disk snapshots, plus the active live snapshot exactly once. */
    public static Snapshot aggregate(List<Snapshot> accounts, Snapshot active,long revision,boolean incomplete) {
        Objects.requireNonNull(active);
        Map<String,Snapshot> owners=new TreeMap<>();
        for (Snapshot candidate:accounts) {
            if (candidate.accountId().equals(active.accountId())) continue;
            if (candidate.accountId().isEmpty() || !candidate.available() || candidate.allAccounts()) {
                incomplete=true;
                continue;
            }
            owners.merge(candidate.accountId(),candidate,(a,b)->a.revision()>=b.revision()?a:b);
        }
        if (!active.accountId().isEmpty() && active.available() && !active.allAccounts()) {
            owners.put(active.accountId(),active);
        } else if (!active.accountId().isEmpty()) incomplete=true;
        var fights=new ArrayList<Fight>();
        var byDay=new HashMap<DayKey,Counts>();
        var lifetime=new HashMap<String,Counts>();
        var servers=new TreeSet<String>();
        var boundaries=new HashMap<String,LocalDate>();
        LocalDate retainedFrom=null;
        for (Snapshot owner:owners.values()) {
            for (String server:owner.servers()) if (!server.isEmpty()) servers.add(server);
            owner.lifetime().forEach((key,value)->lifetime.merge(key,value,Counts::acrossOwners));
            if (owner.retainedFrom()!=null) {
                LocalDate cut=owner.retainedFrom();
                if (retainedFrom==null || retainedFrom.isBefore(cut)) retainedFrom=cut;
                for (String server:owner.servers()) boundaries.merge(server,cut,(a,b)->a.isAfter(b)?a:b);
            }
            // Global lifetime ("") and per-server lifetime are separate; days have only real server keys.
            for (Day day:owner.days()) if (!day.server().isEmpty()) {
                byDay.merge(new DayKey(day.date(),day.server()),day.counts(),Counts::acrossOwners);
            }
            for (Fight f:owner.fights()) {
                fights.add(new Fight(f.id(),f.start(),f.durationMs(),f.server(),f.outcome(),f.self(),
                        f.opponents(),f.events(),f.metrics(),owner.accountId(),owner.accountName()));
            }
        }
        var days=new ArrayList<Day>(byDay.size());
        byDay.forEach((key,c)->days.add(new Day(key.date(),key.server(),c)));
        days.sort(Comparator.comparing(Day::date).thenComparing(Day::server));
        fights.sort(HISTORY_ORDER);
        return new Snapshot(active.accountId(),active.accountName(),!owners.isEmpty(),revision,
                List.copyOf(servers),fights,days,lifetime,retainedFrom,new Coverage(owners.size(),incomplete,true,boundaries));
    }

    public static View select(Snapshot snapshot,int periodDays,String server,Instant now,ZoneId zone) {
        Objects.requireNonNull(snapshot); Objects.requireNonNull(server);
        Objects.requireNonNull(now); Objects.requireNonNull(zone);
        if (periodDays!=0 && periodDays!=7 && periodDays!=30) throw new IllegalArgumentException("period");
        LocalDate to=now.atZone(zone).toLocalDate();
        LocalDate from=periodDays==0?to:to.minusDays(periodDays-1L);
        if (!snapshot.available()) return new View(snapshot,List.of(),List.of(),null,from,to,zone,server,periodDays,snapshot.incomplete());
        Instant boundary=periodDays==0?Instant.MIN:from.atStartOfDay(zone).toInstant();
        Instant end=to.plusDays(1).atStartOfDay(zone).toInstant();
        List<Fight> fights=new ArrayList<>();
        List<Day> days=new ArrayList<>();
        LocalDate oldest=to;
        Counts total=null;
        for (Fight fight:snapshot.fights()) {
            if ((!server.isEmpty() && !server.equals(fight.server())) || fight.start().isBefore(boundary) || !fight.start().isBefore(end)) continue;
            fights.add(fight);
            if (periodDays==0) {
                LocalDate date=fight.start().atZone(zone).toLocalDate();
                if (date.isBefore(oldest)) oldest=date;
            }
        }
        for (Day day:snapshot.days()) {
            if ((!server.isEmpty() && !server.equals(day.server())) || day.date().isAfter(to)
                || (periodDays!=0 && day.date().isBefore(from))) continue;
            days.add(day);
            total=total==null?day.counts():total.plus(day.counts());
            if (periodDays==0 && day.date().isBefore(oldest)) oldest=day.date();
        }
        if (periodDays==0) {
            from=oldest;
            total=snapshot.lifetime().getOrDefault(server,total);
        }
        LocalDate cutoff=snapshot.retainedFrom(server);
        boolean partial=snapshot.incomplete() || (cutoff!=null && (periodDays==0 || from.isBefore(cutoff)));
        fights.sort(HISTORY_ORDER);
        days.sort(Comparator.comparing(Day::date).thenComparing(Day::server));
        return new View(snapshot,fights,days,total,from,to,zone,server,periodDays,partial);
    }
}
