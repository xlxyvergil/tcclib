package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Geometric facing of a particle quad or ribbon. Camera-facing billboards and horizontal ground
 * quads are distinct geometry and must not share one code path by assumption.
 */
public enum FxDisplayPlane {
    CAMERA_FACING,
    HORIZONTAL
}
