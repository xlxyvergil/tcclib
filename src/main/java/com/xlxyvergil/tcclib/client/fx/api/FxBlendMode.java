package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Blend families that must be batched separately to preserve visible ordering. VERSION_PROFILE is
 * for a profile-defined custom state and requires a profile id in the material specification.
 */
public enum FxBlendMode {
    ALPHA,
    ADDITIVE,
    OPAQUE,
    VERSION_PROFILE
}
