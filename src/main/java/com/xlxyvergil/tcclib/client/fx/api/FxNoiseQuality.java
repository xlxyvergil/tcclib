package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Noise field quality carried by authored resources. The 1.20 candidates store NOISE_2D; the
 * 1.21 candidates store NOISE_3D (some with the separate legacy flag set). Mapping either enum to
 * a concrete evaluator/field is C's oracle-calibrated job, not a claim made by this carrier.
 */
public enum FxNoiseQuality {
    NOISE_2D,
    NOISE_3D
}
