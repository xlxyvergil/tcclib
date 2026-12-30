package com.xlxyvergil.xlvlib.effect;

/** Shared ordinary and projectile triggered-effect rank calculation. */
public final class EffectLevels {
    private EffectLevels() { }
    public static int displayLevel(int baseLevel, int perRank, int currentRank) {
        return (int) Math.min(128L, (long) baseLevel + (long) Math.max(0, currentRank) * perRank);
    }
}
