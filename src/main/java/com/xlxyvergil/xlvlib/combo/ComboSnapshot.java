package com.xlxyvergil.xlvlib.combo;

/** Immutable snapshot; produced and consumed on the appropriate game thread. */
public record ComboSnapshot(int initial, int combat, int count, int multiplier,
                            long remainingTicks, long durationTicks) {
    public static final ComboSnapshot EMPTY = new ComboSnapshot(0, 0, 0, 0, 0, 0);
    public static final int MAX_COUNT = 220;

    public static ComboSnapshot of(int initial, int combat, long remaining, long duration) {
        int active = remaining > 0 ? combat : 0;
        int count = (int) Math.min(MAX_COUNT, (long) initial + active);
        int tier = count == 0 ? 0 : Math.min(12, 1 + count / 20);
        return new ComboSnapshot(initial, active, count, tier, active == 0 ? 0 : remaining, active == 0 ? 0 : duration);
    }

    public double progress() { return multiplier == 12 ? 1.0 : (count % 20) / 20.0; }
}
