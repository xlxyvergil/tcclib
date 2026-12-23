package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Host/local authoring transform. Parent scale is kept separate from particle size so kernels
 * can apply the profile-defined order of parent scaling, birth size, lifetime size and half-width.
 */
public record FxTransform(FxVec3 translation, FxQuat rotation, FxVec3 scale) {

    public FxTransform {
        Objects.requireNonNull(translation, "translation");
        Objects.requireNonNull(rotation, "rotation");
        Objects.requireNonNull(scale, "scale");
    }
}
