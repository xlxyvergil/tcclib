package com.xlxyvergil.xlvlib.shield;

/** Pure finite-valued calculations shared by the two platform engines. */
public final class ShieldMath {
    public static final double MAX_CAPACITY = 1_000_000.0;
    public static final double MAX_MULTIPLIER = 10_000.0;
    public static final double MAX_DELAY = 86_400.0;
    private ShieldMath() { }
    public static double bounded(double value, double max) {
        if (!Double.isFinite(value) || value <= 0.0) return 0.0;
        return Math.min(value, max);
    }
    public static double shieldDamage(double amount, double reduction) {
        return bounded(amount, Double.MAX_VALUE) * (1.0 - bounded(reduction, 1.0));
    }
    public static double regenPerTick(double capacity, double multiplier) {
        capacity = bounded(capacity, MAX_CAPACITY);
        if (capacity == 0.0) return 0.0;
        return (15.0 + 0.05 * capacity) * bounded(multiplier, MAX_MULTIPLIER) / 20.0;
    }
    public static long regenDelayTicks(double normal, double extra, boolean depleted) {
        return (long) Math.ceil(20.0 * (bounded(normal, MAX_DELAY) + (depleted ? bounded(extra, MAX_DELAY) : 0.0)));
    }
    public static int gateTicks(double peak) {
        peak = bounded(peak, MAX_CAPACITY);
        if (peak == 0.0) return 0;
        double seconds = peak < 53.0 ? peak / 180.0 + 1.0 / 3.0
                : peak < 1150.0 ? Math.pow(peak / 350.0, 0.65) + 1.0 / 3.0 : 2.5;
        return (int) Math.ceil(20.0 * Math.max(1.0 / 3.0, Math.min(2.5, seconds)));
    }
}
