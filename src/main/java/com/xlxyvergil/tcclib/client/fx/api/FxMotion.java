package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;
import java.util.Optional;

/**
 * Motion modules separate from birth/lifetime visuals. All values are raw; the kernel applies the
 * profile-defined unit conversions, force semantics and update order. A force is not assumed to be
 * a persistent acceleration integrator, and orbital is not linear attraction.
 *
 * <p>Simulation spaces are independent explicit inputs: the owning FxParticleEmitter may simulate
 * WORLD while its force module simulates LOCAL (both stream and outflow do exactly that in the
 * 1.20/1.21 generators/definitions). Never derive forceSpace from the particle space.
 *
 * @param velocityOverLifetimeLinear raw velocityOverLifetime.linear vector
 * @param orbital Optional velocityOverLifetime module: present when enabled, carrying orbital and
 *        eccentric offset vectors plus its mode/speed/space. Empty when the module is disabled.
 * @param forceOverLifetime raw force vector; Optional.empty when force module disabled
 * @param forceSpace REQUIRED explicit force simulation space, independent of particle space and
 *        independent of whether a force vector is present; definitions use LOCAL on World particles
 * @param forceMode raw 1.21 force mode when present; empty for the 1.20 resource format without it
 * @param forceRandomized raw 1.21 force randomized flag (false when the field is absent in 1.20)
 * @param physics Optional physics block when enabled; scalar gravity/friction/collision flags
 * @param noise Optional continuous noise module when enabled
 */
public record FxMotion(FxVector velocityOverLifetimeLinear, Optional<FxOrbital> orbital,
                       Optional<FxVector> forceOverLifetime, FxSimulationSpace forceSpace,
                       Optional<FxForceMode> forceMode, boolean forceRandomized,
                       Optional<FxPhysics> physics, Optional<FxNoise> noise) {

    public FxMotion {
        Objects.requireNonNull(velocityOverLifetimeLinear, "velocityOverLifetimeLinear");
        Objects.requireNonNull(orbital, "orbital");
        Objects.requireNonNull(forceOverLifetime, "forceOverLifetime");
        Objects.requireNonNull(forceSpace, "forceSpace");
        Objects.requireNonNull(forceMode, "forceMode");
        Objects.requireNonNull(physics, "physics");
        Objects.requireNonNull(noise, "noise");
    }
}
