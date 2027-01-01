package com.xlxyvergil.xlvlib.client.shield;

/** Client-only display data, never used for server combat decisions. */
public final class ShieldClientState {
    public record View(int entityId, String dimension, double current, double maximum, boolean depleted, boolean gate) { }
    private static volatile View view;
    private ShieldClientState() { }
    public static void accept(int entityId, String dimension, double current, double maximum, boolean depleted, boolean gate) {
        if (!Double.isFinite(current) || !Double.isFinite(maximum) || current < 0 || maximum < 0 || current > maximum) return;
        view = new View(entityId, dimension, current, maximum, depleted, gate);
    }
    public static View get() { return view; }
    public static void clear() { view = null; }
}
