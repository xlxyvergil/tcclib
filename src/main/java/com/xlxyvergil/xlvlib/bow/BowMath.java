package com.xlxyvergil.xlvlib.bow;

/** Pure, loader-independent arithmetic for bow projectile integrations. */
public final class BowMath {
    private BowMath() { }

    /** Add bonuses before applying the optional independent broadhead factor. */
    public static double damageFactor(double flatBonus, double spectralBonus,
                                      double harmfulBonusPerType, int harmfulTypes,
                                      boolean invisible, boolean broadheadActive,
                                      double broadheadDistance, boolean attackerPresent,
                                      double impactDistance) {
        double additive = 1.0 + flatBonus + (invisible && attackerPresent ? spectralBonus : 0.0)
                + harmfulBonusPerType * Math.max(0, harmfulTypes);
        return additive * (attackerPresent && broadheadActive && impactDistance >= broadheadDistance ? 1.8 : 1.0);
    }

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

    public static double critChance(double current, double base, double bonus, boolean headshot) {
        return current + (headshot ? base * bonus : 0.0);
    }

    public static boolean fallbackHeadshot(double relativeY, double eyeHeight) {
        return relativeY > eyeHeight - 0.25 && relativeY < eyeHeight + 0.25;
    }
}
