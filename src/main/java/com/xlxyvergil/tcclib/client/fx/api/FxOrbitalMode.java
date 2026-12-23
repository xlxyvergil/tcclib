package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Orbital integration mode authored on velocityOverLifetime. The built-in 1.20 and 1.21 definition
 * resources both carry ANGULAR_VELOCITY. No other mode is added until an actually used definition
 * provides profile evidence; implementations must not silently map an unknown mode to this constant.
 */
public enum FxOrbitalMode {
    ANGULAR_VELOCITY
}
