package com.xlxyvergil.xlvlib.bow;

import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;

/** Inert, card-agnostic contracts for the bow engine and extension callbacks. */
public final class BowContracts {
    private BowContracts() { }

    /**
     * Immutable shot snapshot. Core fields cover generic projectile mechanics; {@link #extras()} is an
     * opaque namespaced payload populated by providers and interpreted only by their own callbacks.
     */
    public record Snapshot(UUID shooter, double damageBonus, double projectileSpeedBonus,
                           double drawSpeedBonus, double extraArrows, double penetration, double headshotBonus,
                           Map<String, Double> extras) {
        public Snapshot {
            extras = extras == null ? Map.of() : Map.copyOf(extras);
        }

        public double extra(String key, double fallback) {
            Double value = extras.get(key);
            return value == null ? fallback : value;
        }
    }

    /** World collision position, scoped to the projectile and victim. */
    public record Hit(UUID projectile, UUID victim, double x, double y, double z,
                      boolean headshot) { }

    @FunctionalInterface
    public interface SnapshotProvider<W> {
        Snapshot resolve(W firingWeapon, UUID shooter);
    }

    /** Invoked once after a matching hit was successfully applied to the victim (server-side). */
    @FunctionalInterface
    public interface HitCallback {
        void onHit(Snapshot snapshot, Hit hit, LivingEntity shooter);
    }

    /** Adjusts crit chance for a matching snapshotted projectile hit; return the modified chance. */
    @FunctionalInterface
    public interface CritCallback {
        double chance(Snapshot snapshot, Hit hit, double baseChance, double currentChance);
    }

    /** Adjusts the generic arrow damage factor before hurt settlement; callbacks run in registration order. */
    @FunctionalInterface
    public interface DamageModifier {
        double apply(Snapshot snapshot, Hit hit, AbstractArrow arrow, LivingEntity shooter, Entity target, double factor);
    }
}
