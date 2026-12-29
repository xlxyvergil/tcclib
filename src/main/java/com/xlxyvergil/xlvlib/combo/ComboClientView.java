package com.xlxyvergil.xlvlib.combo;

/** Client-only data without client-class references; all access occurs on the client thread. */
public final class ComboClientView {
    private static int initial, combat;
    private static long expiry, duration, upgraded;
    private static String dimension = "";
    private static int previousTier;

    private ComboClientView() {}

    public static void accept(int base, int added, long durationTicks, long endTick, String world) {
        initial = Math.max(0, base);
        combat = Math.max(0, added);
        duration = Math.max(0, durationTicks);
        expiry = endTick;
        dimension = world;
    }

    public static ComboSnapshot snapshot(String world, long now) {
        if (!dimension.equals(world)) return ComboSnapshot.EMPTY;
        long left = Math.min(duration, Math.max(0, expiry - now));
        ComboSnapshot result = ComboSnapshot.of(initial, combat, left, duration);
        if (result.multiplier() > previousTier) upgraded = System.nanoTime();
        previousTier = result.multiplier();
        return result;
    }

    public static boolean highlighted() {
        return upgraded != 0 && System.nanoTime() - upgraded < 500_000_000L;
    }

    public static void clearUnlessWorld(String world) {
        if (!dimension.equals(world)) clear();
    }

    public static void clear() {
        initial = combat = 0;
        duration = expiry = upgraded = 0;
        previousTier = 0;
        dimension = "";
    }
}
