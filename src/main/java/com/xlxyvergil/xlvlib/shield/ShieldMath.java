package com.xlxyvergil.xlvlib.shield;

/** Pure finite-valued calculations shared by the two platform engines. */
public final class ShieldMath {
    public static final double MAX_CAPACITY = 1_000_000.0;
    public static final double MAX_MULTIPLIER = 10_000.0;
    public static final double MAX_DELAY = 86_400.0;
    /** Hard upper bound for any shield gate, in ticks (2.5 seconds). */
    public static final int MAX_GATE_TICKS = 50;
    /** Recovery waits are capped at 48 hours of game time, matching persisted relative ages. */
    public static final long MAX_RECOVERY_TICKS = 3_456_000L;
    private ShieldMath() { }
    public static double bounded(double value, double max) {
        if (!Double.isFinite(value) || value <= 0.0) return 0.0;
        return Math.min(value, max);
    }
    public static double regenPerTick(double capacity, double multiplier) {
        capacity = bounded(capacity, MAX_CAPACITY);
        if (capacity == 0.0) return 0.0;
        return (15.0 + 0.05 * capacity) * bounded(multiplier, MAX_MULTIPLIER) / 20.0;
    }
    public static long regenDelayTicks(double normal, double extra, boolean depleted) {
        return (long) Math.ceil(20.0 * (bounded(normal, MAX_DELAY) + (depleted ? bounded(extra, MAX_DELAY) : 0.0)));
    }
    /** Gate length for a break, derived from the attribute maximum shield capacity. */
    public static int gateTicks(double capacity) {
        capacity = bounded(capacity, MAX_CAPACITY);
        if (capacity == 0.0) return 0;
        double seconds = capacity < 53.0 ? capacity / 180.0 + 1.0 / 3.0
                : capacity < 1150.0 ? Math.pow(capacity / 350.0, 0.65) + 1.0 / 3.0 : 2.5;
        return (int) Math.ceil(20.0 * Math.max(1.0 / 3.0, Math.min(2.5, seconds)));
    }
    /** Clamps a caller supplied gate duration; values <= 0 clear the gate. */
    public static int clampGateTicks(int ticks) {
        return Math.max(0, Math.min(MAX_GATE_TICKS, ticks));
    }
    /** Converts seconds to a clamped gate length; values <= 0 clear the gate. */
    public static int gateTicksFromSeconds(double seconds) {
        if (!Double.isFinite(seconds)) throw new IllegalArgumentException("Non-finite gate duration");
        if (seconds <= 0.0) return 0;
        double ticks = Math.ceil(20.0 * seconds);
        return ticks >= MAX_GATE_TICKS ? MAX_GATE_TICKS : (int) ticks;
    }
    /**
     * Ticks required to refill from empty using the current attributes:
     * ceil(20 * (delay + breakExtraDelay + capacity / ((15 + 0.05 * capacity) * multiplier))).
     * Returns Long.MAX_VALUE when the shield cannot naturally refill (capacity or multiplier <= 0).
     */
    public static long recoveryTicks(double capacity, double multiplier, double delay, double extraDelay) {
        double cap = bounded(capacity, MAX_CAPACITY);
        double mult = bounded(multiplier, MAX_MULTIPLIER);
        if (cap <= 0.0 || mult <= 0.0) return Long.MAX_VALUE;
        double regenPerSecond = (15.0 + 0.05 * cap) * mult;
        double seconds = bounded(delay, MAX_DELAY) + bounded(extraDelay, MAX_DELAY) + cap / regenPerSecond;
        double ticks = Math.ceil(20.0 * seconds);
        if (!Double.isFinite(ticks) || ticks >= (double) MAX_RECOVERY_TICKS) return MAX_RECOVERY_TICKS;
        return Math.max(0L, (long) ticks);
    }
    /** Safe elapsed comparison: clock rollback or overflow is treated as "not recovered yet". */
    public static boolean recoveryComplete(long now, long lastEmptyTick, long recoveryTicks) {
        if (recoveryTicks == Long.MAX_VALUE) return false;
        if (now < lastEmptyTick) return false;
        long elapsed = now - lastEmptyTick;
        return elapsed >= 0L && elapsed >= recoveryTicks;
    }
}
