package com.xlxyvergil.xlvlib.bow;

import java.util.UUID;

/** Inert contracts for the bow engine. No handler or mixin is registered yet. */
public final class BowContracts {
    private BowContracts() { }

    /** Values are resolved from the actual weapon at firing; fractions are additive. */
    public record Snapshot(UUID shooter, double damageBonus, double projectileSpeedBonus,
                           double drawSpeedBonus, double extraArrows, double penetration, double headshotBonus,
                           double primaryCritBonus, boolean broadheadActive, double broadheadDistance,
                           double spectralBonus, double harmfulEffectBonus,
                           double tempoSpeed, int tempoTicks) { }

    /** World collision position, scoped to the projectile and victim. */
    public record Hit(UUID projectile, UUID victim, double x, double y, double z,
                      boolean headshot) { }

    @FunctionalInterface
    public interface SnapshotProvider<W> {
        Snapshot resolve(W firingWeapon, UUID shooter);
    }

    @FunctionalInterface
    public interface HitCallback {
        void onHit(Snapshot snapshot, Hit hit);
    }

    @FunctionalInterface
    public interface CritCallback {
        double chance(Snapshot snapshot, Hit hit, double baseChance, double currentChance);
    }
}
