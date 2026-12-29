package com.xlxyvergil.xlvlib.bow;

/** Pure, loader-independent arithmetic for bow projectile integrations. */
public final class BowMath {
    private BowMath() { }

    /** Fractions must be summed by the caller before this conversion. */
    public static int pierceLevel(int vanilla, double totalExtra) {
        int base = Math.max(0, Math.min(127, vanilla));
        if (!(totalExtra > 0.0)) return base;
        return (int) Math.min(127.0, base + Math.floor(totalExtra + 1.0e-9));
    }

    /** random must be uniformly distributed over [0, 1). */
    public static int extraArrows(double expectation, double random) {
        if (!(random >= 0.0 && random < 1.0)) throw new IllegalArgumentException("random outside [0,1)");
        if (!(expectation > 0.0)) return 0;
        double whole = Math.floor(expectation);
        if (whole >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
        return (int) whole + (random < expectation - whole ? 1 : 0);
    }

    public static int chargeTicks(int vanillaTicks, double speedMultiplier) {
        if (!(speedMultiplier > 0.0) || !Double.isFinite(speedMultiplier)) return Math.max(1, vanillaTicks);
        return Math.max(1, (int) Math.ceil(vanillaTicks / speedMultiplier));
    }

}
