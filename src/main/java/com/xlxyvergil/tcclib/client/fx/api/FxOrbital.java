package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;
import java.util.Optional;

/**
 * Raw velocityOverLifetime module inputs: orbital rate vector, eccentric center-offset vector,
 * orbital mode, speed modifier, optional radial rate and optional authored simulation space.
 * The module is kept as a whole when enabled because even a zero orbital vector uses its mode and
 * speed modifier for linear motion. Values are raw; tick conversion, rotation direction, axis
 * transform and update order are measured from each version's runtime profile. This is not a straight
 * target interpolation.
 *
 * @param mode raw orbitalMode (ANGULAR_VELOCITY in both built-in definition versions)
 * @param orbitalVelocity raw orbital vector components (for example orbitalY)
 * @param centerOffset raw eccentric local offset vector (curve-driven center X shrink etc.)
 * @param speedModifier raw speed modifier number (constant 1 on the definitions)
 * @param radialVelocity raw 1.21 radial rate when present; Optional.empty when the 1.20 resource
 *                       format has no such field (do not fabricate a default)
 * @param space raw authored velocity space when present (1.21 stores LOCAL); empty when the 1.20
 *              resource format has no explicit space field
 */
public record FxOrbital(FxOrbitalMode mode, FxVector orbitalVelocity, FxVector centerOffset,
                        FxNumber speedModifier, Optional<FxNumber> radialVelocity,
                        Optional<FxSimulationSpace> space) {

    public FxOrbital {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(orbitalVelocity, "orbitalVelocity");
        Objects.requireNonNull(centerOffset, "centerOffset");
        Objects.requireNonNull(speedModifier, "speedModifier");
        Objects.requireNonNull(radialVelocity, "radialVelocity");
        Objects.requireNonNull(space, "space");
    }
}
