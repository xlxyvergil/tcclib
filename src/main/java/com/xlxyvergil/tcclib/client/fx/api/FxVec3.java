package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Immutable three-component float value used for neutral geometry data.
 * Units are carried unchanged; consumers calibrate coordinate conventions against the jar oracle.
 */
public record FxVec3(float x, float y, float z) {

    public static final FxVec3 ZERO = new FxVec3(0.0f, 0.0f, 0.0f);
}
