package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Birth-time raw inputs. positionShape and directionShape are separate: a Circle cannot stand in
 * for Cone(angle=0)'s axial initial velocity. speed is the raw initial-speed scalar along the
 * direction shape; lifetime is in client ticks; size is the base size, not automatically a radius
 * or diameter. spawnOffset is in the emitter's local frame. All randomness here is sampled once at
 * birth from the particle's isolated stream and stored with the particle.
 *
 * <p>Scalar size/startRotation scope (R2 mapping check): every enabled formal definition in both
 * versions, and every built-in resource definitions, authors startSize x=y=z (uniform). All enabled
 * definitions author startRotation x=y=z=0; the only non-zero z-roll/random initial rotation and
 * rotationOverLifetime in source belongs to disabled sigil_glow, which is not implemented. A scalar
 * FxNumber/float therefore covers the enabled used set; implementations must reject a non-uniform exported vector
 * instead of silently dropping axes and request an API extension if a real enabled resource needs it.
 */
public record FxParticleBirth(FxSpawnShapeSpec positionShape, FxSpawnShapeSpec directionShape,
                              FxNumber lifetimeTicks, FxNumber speed, FxNumber size,
                              FxColorSource color, float startRotation, FxVec3 spawnOffset) {

    public FxParticleBirth {
        Objects.requireNonNull(positionShape, "positionShape");
        Objects.requireNonNull(directionShape, "directionShape");
        Objects.requireNonNull(lifetimeTicks, "lifetimeTicks");
        Objects.requireNonNull(speed, "speed");
        Objects.requireNonNull(size, "size");
        Objects.requireNonNull(color, "color");
        Objects.requireNonNull(spawnOffset, "spawnOffset");
    }
}
