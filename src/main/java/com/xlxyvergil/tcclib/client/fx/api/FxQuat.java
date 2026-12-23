package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Immutable rotation value in quaternion form (x, y, z, w). Axis conventions are defined by the active profile.
 */
public record FxQuat(float x, float y, float z, float w) {

    public static final FxQuat IDENTITY = new FxQuat(0.0f, 0.0f, 0.0f, 1.0f);
}
