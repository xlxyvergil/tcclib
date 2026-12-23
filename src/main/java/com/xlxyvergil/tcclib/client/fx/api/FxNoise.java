package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;
import java.util.Optional;

/**
 * Raw continuous-noise module fields actually authored on formal particles. Noise is a continuous
 * seeded field evaluated along simulation state, never per-frame random jitter. The 1.20 definitions
 * carry Noise2D without a legacy flag; the 1.21 definitions carry Noise3D plus a legacy flag (set
 * true for sigil_dust and teshin_spark legacy paths). Remap is disabled on every legacy definition
 * and is intentionally not expanded into an unused engine feature.
 *
 * @param quality raw authored noise quality
 * @param legacy raw 1.21 legacy flag; Optional.empty when absent from the 1.20 resource format
 * @param frequency raw frequency number
 * @param position raw three-component noise position/strength vector
 * @param rotation raw rotation contribution number
 * @param size raw size contribution number
 */
public record FxNoise(FxNoiseQuality quality, Optional<Boolean> legacy, FxNumber frequency,
                      FxVector position, FxNumber rotation, FxNumber size) {

    public FxNoise {
        Objects.requireNonNull(quality, "quality");
        Objects.requireNonNull(legacy, "legacy");
        Objects.requireNonNull(frequency, "frequency");
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(rotation, "rotation");
        Objects.requireNonNull(size, "size");
    }
}
