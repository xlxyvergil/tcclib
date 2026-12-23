package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Lifetime-varying raw visual inputs. Size is kept apart from parent scale and render half-width.
 * Color is typically combined with birth color by the kernel; in particular a white birth must not
 * erase the lifetime rainbow, and alpha/rounding/stop behavior is profile-defined. Rotation delta
 * uses the profile-defined axis and units.
 *
 * <p>Scalar size/rotationDelta scope (R2 mapping check): in both versions' enabled definitions and
 * built-in definitions, sizeOverLifetime x=y=z carries the same curve/constant whenever enabled;
 * rotationOverLifetime is disabled with roll=pitch=yaw=0 on all enabled definitions. Only the
 * excluded sigil_glow enables roll. The scalar fields therefore cover the enabled used set; a
 * non-uniform exported vector or enabled pitch/yaw must be reported rather than collapsed by the implementation.
 */
public record FxParticleOverLifetime(FxNumber size, FxColorSource color, FxNumber rotationDelta) {

    public FxParticleOverLifetime {
        Objects.requireNonNull(size, "size");
        Objects.requireNonNull(color, "color");
        Objects.requireNonNull(rotationDelta, "rotationDelta");
    }
}
