package com.he.vantuz.module.combat;

import java.util.ArrayList;
import java.util.List;

/** While use is held, every server-confirmed charge yields exactly one shot; nothing fires without one. */
public final class PerfectDelayCheck {
    public static void main(String[] args) {
        int scenarios = 0, decisionTicks = 0, repeated = 0, exact = 0;

        // 1. Invariants across timing combinations: charge time, firing availability, server
        //    inventory-sync delay, vanilla use cooldown, enable-while-held and release tick.
        for (int confirm : new int[]{0, 1, 2, 5, 10, 24, 25, 40, 65, 119}) {
            for (int ready : new int[]{0, 5, 65, 140}) {
                for (int sync : new int[]{1, 2, 5, 20}) {
                    for (int cooldown : new int[]{0, 4}) {
                        for (boolean ignoreHold : new boolean[]{false, true}) {
                            for (int releaseAt : new int[]{-1, 0, 1, 10, 70, 141, 240}) {
                                var shots = simulate(confirm, ready, sync, cooldown, ignoreHold, releaseAt, 600);
                                if (ignoreHold && !shots.isEmpty()) {
                                    throw new AssertionError("fired while enable-hold was ignored");
                                }
                                for (int i = 0; i < shots.size(); i++) {
                                    int t = shots.get(i);
                                    if (releaseAt >= 0 && t >= releaseAt) {
                                        throw new AssertionError("shot after release: " + t + " >= " + releaseAt);
                                    }
                                    if (i > 0 && t <= shots.get(i - 1)) {
                                        throw new AssertionError("two shots in one tick");
                                    }
                                }
                                if (!ignoreHold && releaseAt < 0) {
                                    if (shots.size() < 2) {
                                        throw new AssertionError("did not repeat while held: " + confirm + "/" + ready
                                                + "/" + sync + "/" + cooldown + " shots=" + shots);
                                    }
                                    repeated++;
                                }
                                scenarios++;
                                decisionTicks += 600;
                            }
                        }
                    }
                }
            }
        }

        // 2. Exact schedule with no vanilla use cooldown and the button never released:
        //    first shot when the first charge is confirmed and available; then the server must
        //    clear the spent charge, a new charge must be confirmed and available, and so on.
        for (int confirm : new int[]{0, 1, 2, 5, 10, 24, 25, 40}) {
            for (int ready : new int[]{1, 5, 65}) {
                for (int sync : new int[]{1, 2, 5, 20}) {
                    int period = sync + Math.max(confirm, ready);
                    var expected = new ArrayList<Integer>();
                    for (int t = Math.max(confirm, ready); t < 600; t += period) expected.add(t);
                    var actual = simulate(confirm, ready, sync, 0, false, -1, 600);
                    if (!actual.equals(expected)) {
                        throw new AssertionError("schedule " + confirm + "/" + ready + "/" + sync
                                + " expected=" + expected + " actual=" + actual);
                    }
                    exact++;
                }
            }
        }

        // 3. Owned-charge state machine: no arm -> no shot even with a charged item; a spent
        //    shot is never reused until the same crossbow is observed uncharged; release clears it.
        var cycle = new PerfectDelay.Cycle();
        if (cycle.consume(true, true)) throw new AssertionError("unowned charged item");
        cycle.arm();
        if (!cycle.consume(true, true)) throw new AssertionError("first confirmed charge did not fire");
        cycle.arm(); // duplicate press while the shot is still unacknowledged
        for (int i = 0; i < 50; i++) if (cycle.consume(true, true)) throw new AssertionError("reused spent shot");
        cycle.observe(true);
        if (cycle.consume(true, true)) throw new AssertionError("reused spent shot while still charged");
        cycle.observe(false); // server inventory sync cleared CHARGED_PROJECTILES
        cycle.arm();
        if (cycle.consume(false, true)) throw new AssertionError("fired without a confirmed charge");
        if (!cycle.consume(true, true)) throw new AssertionError("next held cycle did not fire");
        cycle.cancel();
        if (cycle.consume(true, true)) throw new AssertionError("fired after release");
        cycle.arm();
        if (!cycle.consume(true, true)) throw new AssertionError("charge after release did not fire");

        System.out.println("PerfectDelayCheck PASS scenarios=" + scenarios + " decisionTicks=" + decisionTicks
                + " repeated=" + repeated + " exactSchedules=" + exact);
    }

    /** Models one held button across ticks: vanilla may start charges, only poll() fires them. */
    private static List<Integer> simulate(int confirm, int ready, int sync, int cooldown,
                                          boolean ignoreHold, int releaseAt, int ticks) {
        var cycle = new PerfectDelay.Cycle();
        var shots = new ArrayList<Integer>();
        if (cycle.consume(true, true)) throw new AssertionError("unowned charged item");
        boolean held = true, ignoring = ignoreHold, using = false, clientCharged = ignoreHold;
        int chargeStart = -1, chargeAt = Integer.MAX_VALUE, clearAt = Integer.MAX_VALUE;
        int nextUseAllowed = 0, lastShot = -1, lastShotChargeStart = -1;
        for (int t = 0; t < ticks; t++) {
            if (t == releaseAt) {
                cycle.cancel();
                held = false;
                ignoring = false;
                using = false;
                clientCharged = false;
            }
            if (!held) {
                if (cycle.consume(true, true)) throw new AssertionError("fired after release at " + t);
                continue;
            }
            // Server inventory sync after our shot: the same crossbow is now uncharged.
            if (cycle.spent && t >= clearAt) {
                clientCharged = false;
                cycle.observe(false);
            }
            // Vanilla held-repeat doItemUse: uncharged crossbow, use held, vanilla cooldown elapsed,
            // and heldCrossbowResult lets it through (not spent, not ignored, not charged).
            if (!using && !ignoring && !cycle.spent && !clientCharged && t >= nextUseAllowed) {
                using = true;
                cycle.arm();
                chargeStart = t;
                chargeAt = t + confirm;
                nextUseAllowed = t + cooldown;
            }
            if (using && t >= chargeAt) clientCharged = true;
            boolean available = using && t - chargeStart >= ready;
            if (cycle.consume(clientCharged, available)) {
                if (!using || t < chargeAt || !available) {
                    throw new AssertionError("shot without confirmation/availability "
                            + confirm + "/" + ready + "/" + sync + " @ " + t);
                }
                if (chargeStart <= lastShot || chargeStart == lastShotChargeStart) {
                    throw new AssertionError("shot without a new confirmed charge @ " + t);
                }
                if (!cycle.spent || cycle.charging) throw new AssertionError("shot did not spend the cycle");
                shots.add(t);
                lastShot = t;
                lastShotChargeStart = chargeStart;
                // The module stops using and fires: the local stack stays charged until the sync.
                using = false;
                clearAt = t + sync;
            }
        }
        return shots;
    }
}
