package com.he.vantuz.gui.statistics;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Snapshot revision, local midnight and the two shared filters are the only invalidators.
 * All pages, popups and exports receive one coherent view; never relabel a previous account.
 */
final class CenterShellSelection {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("ru"));
    private CenterData.Source source;
    private long epoch;
    private CenterData.Snapshot snapshot;
    private CenterData.View view;
    private int period = 0;
    private String server = "";
    private List<String> options = List.of("");
    private String dates = "";
    enum Change { NONE, UPDATE, ACCOUNT }

    Change refresh(CenterData.Source next, Clock clock) {
        CenterData.Snapshot data = next.snapshot();
        ZoneId zone = clock.getZone();
        Instant now = clock.instant();
        long selectedEpoch = next.sessionEpoch();
        boolean account = source != next || epoch != selectedEpoch || snapshot == null || snapshot.available() != data.available()
                || !snapshot.accountId().equals(data.accountId()) || !snapshot.accountName().equals(data.accountName());
        boolean changed = account || snapshot.revision() != data.revision();
        if (account) {
            source = next;
            epoch = selectedEpoch;
            server = "";
        }
        if (!changed && view != null && period == view.periodDays() && server.equals(view.server())
                && zone.equals(view.zone()) && LocalDate.ofInstant(now, zone).equals(view.to()))
            return Change.NONE;
        snapshot = data;
        if (changed) {
            var names = new LinkedHashSet<String>();
            names.add("");
            if (data.available()) {
                for (String name : data.servers()) if (!name.isBlank()) names.add(name);
                // A server disappearing must not silently widen the user's export selection.
                if (!server.isEmpty()) names.add(server);
            }
            options = List.copyOf(names);
        }
        view = CenterData.select(data, period, server, now, zone);
        dates = dateRange(view);
        return account ? Change.ACCOUNT : Change.UPDATE;
    }

    // A playtime tick may advance the revision between rendering and dispatch. Only stale
    // routes, dates, server options or fight rows can invalidate the registered actions.
    boolean canDispatch(CenterData.View previous) {
        if (previous == null || view == null) return false;
        if (previous == view) return true;
        var a = previous.snapshot();
        var b = view.snapshot();
        return a.available() == b.available() && a.accountId().equals(b.accountId())
                && a.accountName().equals(b.accountName()) && a.accountCount() == b.accountCount()
                && a.incomplete() == b.incomplete() && a.servers().equals(b.servers())
                && previous.periodDays() == view.periodDays() && previous.server().equals(view.server())
                && previous.zone().equals(view.zone()) && previous.from().equals(view.from())
                && previous.to().equals(view.to()) && previous.fights().equals(view.fights());
    }

    CenterData.View view() { return view; }
    List<String> servers() { return options; }
    String dates() { return dates; }
    int period() { return period; }
    String server() { return server; }

    void period(int value) {
        if (value != 7 && value != 30 && value != 0) throw new IllegalArgumentException("period");
        period = value;
    }
    void server(String value) {
        if (!options.contains(Objects.requireNonNull(value))) throw new IllegalArgumentException("server");
        server = value;
    }

    static String scope(CenterData.Snapshot snapshot) {
        return "Все аккаунты · " + snapshot.accountCount()
                + (snapshot.incomplete() ? " · неполные данные" : "");
    }

    static String ownerLabel(CenterData.Snapshot snapshot, CenterData.Fight fight) {
        if (!fight.ownerName().isBlank()) return fight.ownerName();
        String id = CenterData.ownerId(snapshot, fight);
        if (!id.isEmpty() && id.equals(snapshot.accountId()) && !snapshot.accountName().isBlank())
            return snapshot.accountName();
        return id.isEmpty() ? "Неизвестный аккаунт" : "Аккаунт · " + id.substring(0, Math.min(8, id.length()));
    }

    static String dateRange(CenterData.View v) {
        if (!v.snapshot().available()) return "Данные статистики недоступны";
        String range;
        if (v.periodDays() == 0 && v.fights().isEmpty() && v.days().isEmpty())
            range = "Всё время · нет записей с датой";
        else {
            LocalDate a = v.from(), b = v.to();
            range = a.equals(b) ? date(b, true) : date(a, a.getYear() != b.getYear()) + " — " + date(b, true);
            if (v.periodDays() == 0) range = "Всё время · " + range;
        }
        LocalDate retained = v.snapshot().retainedFrom(v.server());
        if (retained != null && (v.periodDays() == 0 || v.from().isBefore(retained)))
            range += retained.isAfter(v.to()) ? " · История неполная" : " · История с " + date(retained, true);
        return range;
    }

    static String date(LocalDate d, boolean year) {
        return DATE.format(d).replace(".", "") + (year ? " " + d.getYear() + " г." : "");
    }
}
