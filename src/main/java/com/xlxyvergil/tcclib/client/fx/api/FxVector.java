package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Three independently time-varying raw components (for example curve-driven force or orbital
 * center offsets). Component order matches the simulation frame selected by the parent module.
 */
public record FxVector(FxNumber x, FxNumber y, FxNumber z) {

    public FxVector {
        Objects.requireNonNull(x, "x");
        Objects.requireNonNull(y, "y");
        Objects.requireNonNull(z, "z");
    }
}
