package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Immutable render-time view of one live particle. position is interpolated for display only;
 * previousPosition/age/size/rotation/color are snapshots of simulated state. Render backends may
 * interpolate geometry but never write back into particle tables or trail histories.
 *
 * <p>size/rotation are scalar because the enabled used definitions only require uniform particle
 * size and zero start rotation with rotationOverLifetime disabled (see FxParticleBirth and
 * FxParticleOverLifetime R2 notes). They are not a general 3-axis Euler/quaternion carrier.
 */
public record FxParticleView(FxInstanceId instanceId, String emitterId, FxVec3 position,
                             FxVec3 previousPosition, float ageTicks, float lifetimeTicks,
                             float size, float rotation, FxColor color, FxMaterial material,
                             FxBloomBinding bloom) {

    public FxParticleView {
        Objects.requireNonNull(instanceId, "instanceId");
        Objects.requireNonNull(emitterId, "emitterId");
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(previousPosition, "previousPosition");
        Objects.requireNonNull(color, "color");
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(bloom, "bloom");
    }
}
