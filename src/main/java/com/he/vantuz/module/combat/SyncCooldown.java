package com.he.vantuz.module.combat;

/**
 * Monotonic deadline for MaceKiller's post-spoof cooldown. It stores no
 * Minecraft state, so the timer can be checked without a client or a world.
 */
public final class SyncCooldown {
    public static final long NANOS_PER_TICK = 50_000_000L;
    public static final int MIN_TICKS = 1;
    public static final int MAX_TICKS = 40;

    private int ticks = MIN_TICKS;
    private long deadlineNanos;
    private boolean armed;

    /** Clamps a configured duration to the 1..40 tick setting range. */
    public static int clampTicks(double ticks) {
        return (int) Math.max(MIN_TICKS, Math.min(MAX_TICKS, Math.round(ticks)));
    }

    /** Changes the duration of later marks; an active cooldown keeps its deadline. */
    public void setTicks(int ticks) {
        this.ticks = Math.max(MIN_TICKS, Math.min(MAX_TICKS, ticks));
    }

    public void mark(long nowNanos) {
        deadlineNanos = nowNanos + ticks * NANOS_PER_TICK;
        armed = true;
    }

    public boolean active(long nowNanos) {
        return armed && nowNanos - deadlineNanos < 0L;
    }

    public void reset() {
        armed = false;
        deadlineNanos = 0L;
    }
}
