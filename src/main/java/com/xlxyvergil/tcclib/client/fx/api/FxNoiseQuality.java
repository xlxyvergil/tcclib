package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Noise field quality carried by authored resources. The 1.20 definitions store NOISE_2D; the
 * 1.21 definitions store NOISE_3D (some with the separate legacy flag set). Mapping either enum to
 * a concrete evaluator/field is the implementation's profile-defined job, not a claim made by this carrier.
 */
public enum FxNoiseQuality {
    NOISE_2D,
    NOISE_3D
}
