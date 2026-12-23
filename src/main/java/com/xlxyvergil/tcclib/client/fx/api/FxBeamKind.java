package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Beam strip topology. Whether the baseline uses a single camera-facing strip or crossed strips is
 * measured from baseline frames; VERSION_PROFILE selects a renderer-registered topology.
 */
public enum FxBeamKind {
    CAMERA_FACING_STRIP,
    CROSSED_STRIPS,
    VERSION_PROFILE
}
