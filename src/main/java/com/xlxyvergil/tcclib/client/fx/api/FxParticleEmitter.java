package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;
import java.util.Optional;

/**
 * Immutable particle-emitting component of an effect definition. One instance of this component
 * has its own counters, particle table, seed stream and lifecycle; definitions are shared read-only
 * by all instances.
 *
 * @param id component id, unique within the effect definition and addressable through a handle
 * @param enabled authored enable state (disabled definitions stay dormant)
 * @param space WORLD or LOCAL simulation space
 * @param originAnchor optional named host-provided world anchor; empty means host origin
 * @param transform local offset/rotation/scale applied per verified world/local rules
 * @param emission version-profiled emission schedule
 * @param birth birth-time inputs and per-particle fixed randomness
 * @param overLifetime lifetime-varying visuals
 * @param motion raw velocity/orbital/force/noise modules
 * @param trail optional attached history ribbon
 * @param material own asset/render-state descriptor
 * @param bloom per-layer Bloom binding (interpreted with the effect profile's control model)
 */
public record FxParticleEmitter(String id, boolean enabled, FxSimulationSpace space,
                                Optional<String> originAnchor, FxTransform transform, FxEmission emission,
                                FxParticleBirth birth, FxParticleOverLifetime overLifetime, FxMotion motion,
                                Optional<FxTrailSpec> trail, FxMaterial material, FxBloomBinding bloom) {

    public FxParticleEmitter {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("emitter id must not be blank");
        }
        Objects.requireNonNull(space, "space");
        Objects.requireNonNull(originAnchor, "originAnchor");
        Objects.requireNonNull(transform, "transform");
        Objects.requireNonNull(emission, "emission");
        Objects.requireNonNull(birth, "birth");
        Objects.requireNonNull(overLifetime, "overLifetime");
        Objects.requireNonNull(motion, "motion");
        Objects.requireNonNull(trail, "trail");
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(bloom, "bloom");
    }
}
