package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Explicit radial sampling law: uniform radius, uniform area, surface-only and volume are distinct
 * and must never be interchanged silently. VERSION_PROFILE defers to the registered runtime profile.
 */
public enum FxRadialDistribution {
    UNIFORM_RADIUS,
    UNIFORM_AREA,
    SURFACE,
    VOLUME,
    VERSION_PROFILE
}
