package com.he.vantuz.module.combat;

public final class SyncCooldownCheck {
    public static void main(String[] args) {
        final long tick = SyncCooldown.NANOS_PER_TICK;
        assert tick == 50_000_000L : "one tick is 50 ms";

        SyncCooldown cooldown = new SyncCooldown();
        long t0 = 1_000_000_000L;
        assert !cooldown.active(t0) : "idle before the first mark";

        cooldown.setTicks(10);
        cooldown.mark(t0);
        assert cooldown.active(t0) : "active right after mark";
        assert cooldown.active(t0 + tick - 1L) : "active near the start of the cooldown";
        assert cooldown.active(t0 + 10L * tick - 1L) : "active one nanosecond before expiry";
        assert !cooldown.active(t0 + 10L * tick) : "expires exactly at the boundary";
        assert !cooldown.active(t0 + 10L * tick + 1L) : "inactive after expiry";

        long t1 = t0 + 10L * tick + 1L;
        cooldown.mark(t1);
        long t2 = t1 + 3L * tick;
        cooldown.mark(t2);
        assert cooldown.active(t2 + 10L * tick - 1L) : "a repeated mark extends the cooldown";
        assert !cooldown.active(t2 + 10L * tick) : "extended cooldown uses the latest mark";

        cooldown.reset();
        assert !cooldown.active(t2) : "reset clears an active cooldown";
        assert !cooldown.active(t2 + tick) : "reset does not expire by time";

        cooldown.mark(t2);
        assert cooldown.active(t2 + tick - 1L) : "a mark after reset starts a new cooldown";
        cooldown.reset();
        assert !cooldown.active(t2 + tick - 1L) : "reset also clears a re-armed cooldown";

        cooldown.setTicks(1);
        cooldown.mark(t2);
        assert cooldown.active(t2 + tick - 1L) : "one tick lasts 50 ms";
        assert !cooldown.active(t2 + tick) : "one tick expires at 50 ms";

        cooldown.setTicks(0);
        cooldown.mark(t2);
        assert cooldown.active(t2 + tick - 1L) : "lower clamp keeps a 1 tick cooldown";
        assert !cooldown.active(t2 + tick) : "lower clamp expires at 50 ms";

        cooldown.setTicks(41);
        cooldown.mark(t2);
        assert cooldown.active(t2 + 40L * tick - 1L) : "upper clamp keeps a 40 tick cooldown";
        assert !cooldown.active(t2 + 40L * tick) : "upper clamp expires at 2 seconds";

        assert SyncCooldown.clampTicks(-5) == 1 : "clamp lower bound";
        assert SyncCooldown.clampTicks(1) == 1 : "clamp keeps 1";
        assert SyncCooldown.clampTicks(10) == 10 : "clamp keeps 10";
        assert SyncCooldown.clampTicks(40) == 40 : "clamp keeps 40";
        assert SyncCooldown.clampTicks(1000) == 40 : "clamp upper bound";
        System.out.println("Sync cooldown checks passed.");
    }
}
