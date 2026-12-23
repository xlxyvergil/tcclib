package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Raw particle physics inputs that are actually enabled/used by formal definitions. The burst
 * definitions enable physics with scalar gravity, friction and collision disabled. Gravity is a
 * scalar here (not a guessed world-axis vector); tick units and sign/falloff are profile semantics.
 * Bounce fields are not modelled because collision is disabled in the used configurations.
 *
 * @param enabled raw module enable flag (FxMotion carries this Optional only when enabled)
 * @param gravity raw scalar gravity number
 * @param friction raw friction number
 * @param hasCollision raw collision enable flag
 * @param removedWhenCollided raw removal flag retained with the used physics block
 */
public record FxPhysics(boolean enabled, FxNumber gravity, FxNumber friction,
                        boolean hasCollision, boolean removedWhenCollided) {

    public FxPhysics {
        Objects.requireNonNull(gravity, "gravity");
        Objects.requireNonNull(friction, "friction");
    }
}
