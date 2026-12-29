package com.xlxyvergil.xlvlib.bow;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;

/** Inert, card-agnostic contracts for the bow engine and extension callbacks. */
public final class BowContracts {
    private BowContracts() { }

    /**
     * One effect snapshotted at shot time for a registered bow trigger type: the effect registry id,
     * the final amplifier (display level - 1), the duration in ticks, and whether it belongs to the
     * headshot-only trigger category ({@code true}) or the every-successful-hit category ({@code false}).
     */
    public record TriggeredEffect(ResourceLocation effectId, int amplifier, int durationTicks,
                                  boolean headshotOnly) {
        /** Backwards-compatible constructor: an every-hit effect. */
        public TriggeredEffect(ResourceLocation effectId, int amplifier, int durationTicks) {
            this(effectId, amplifier, durationTicks, false);
        }
    }

    /**
     * Immutable shot snapshot. Core fields cover generic projectile mechanics; {@link #extras()} is an
     * opaque namespaced payload populated by providers and interpreted only by their own callbacks.
     * {@link #triggeredEffects()} carries data-driven potion effects resolved from the firing weapon's
     * installed cards at shot time; it is persisted with the arrow and applied by the engine on a
     * matching successful hit (every hit or headshot only, depending on the registered trigger type).
     */
    public record Snapshot(UUID shooter, double damageBonus, double projectileSpeedBonus,
                           double drawSpeedBonus, double extraArrows, double penetration, double headshotBonus,
                           Map<String, Double> extras, List<TriggeredEffect> triggeredEffects) {
        public Snapshot {
            extras = extras == null ? Map.of() : Map.copyOf(extras);
            triggeredEffects = triggeredEffects == null ? List.of() : List.copyOf(triggeredEffects);
        }

        /** Backwards-compatible constructor for providers that do not supply triggered effects. */
        public Snapshot(UUID shooter, double damageBonus, double projectileSpeedBonus,
                        double drawSpeedBonus, double extraArrows, double penetration, double headshotBonus,
                        Map<String, Double> extras) {
            this(shooter, damageBonus, projectileSpeedBonus, drawSpeedBonus, extraArrows, penetration,
                    headshotBonus, extras, List.of());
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
