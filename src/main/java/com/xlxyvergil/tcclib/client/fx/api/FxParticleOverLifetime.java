package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Lifetime-varying raw visual inputs. Size is kept apart from parent scale and render half-width.
 * Color is typically combined with birth color by the kernel; in particular a white birth must not
 * erase the lifetime rainbow, and alpha/rounding/stop behavior is oracle-calibrated. Rotation delta
 * uses the oracle-verified axis and units.
 *
 * <p>Scalar size/rotationDelta scope (R2 mapping check): in both versions' enabled definitions and
 * archived candidates, sizeOverLifetime x=y=z carries the same curve/constant whenever enabled;
 * rotationOverLifetime is disabled with roll=pitch=yaw=0 on all enabled candidates. Only the
 * excluded sigil_glow enables roll. The scalar fields therefore cover the enabled used set; a
 * non-uniform exported vector or enabled pitch/yaw must be reported rather than collapsed by C.
 */
public record FxParticleOverLifetime(FxNumber size, FxColorSource color, FxNumber rotationDelta) {

    public FxParticleOverLifetime {
        Objects.requireNonNull(size, "size");
        Objects.requireNonNull(color, "color");
        Objects.requireNonNull(rotationDelta, "rotationDelta");
    }
}
