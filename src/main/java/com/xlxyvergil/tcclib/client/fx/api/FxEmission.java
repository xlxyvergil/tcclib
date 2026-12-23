package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;
import java.util.Optional;

/**
 * Version-selectable emission program. {@code timingProfile} is a kernel-registered strategy id;
 * C fills the profile from each version's actual jar oracle (for example the observed 1.x Exacting
 * integer-period catch-up behavior). This record freezes only the expressiveness, never a timing
 * algorithm: fractional rates are not approximated by a float accumulator here, and a zero/one
 * duration, looping boundary, age-zero frame and full-pool behavior must be measured per version.
 *
 * @param timingProfile strategy id implemented in fx-kernel; unknown ids are configuration errors
 * @param rate raw emission-rate input whose unit/rounding is defined by the strategy profile
 * @param burst optional burst component
 * @param maxParticles raw particle cap; reaching it has oracle-defined behavior and diagnostics
 * @param startDelayTicks raw emitter start delay in client ticks
 * @param durationTicks raw active duration in client ticks (including the duration=1 boundary)
 * @param looping raw looping flag; stop-with-residual versus hard clear is controlled by handles
 */
public record FxEmission(String timingProfile, FxNumber rate, Optional<FxBurst> burst,
                         int maxParticles, int startDelayTicks, int durationTicks, boolean looping) {

    public FxEmission {
        Objects.requireNonNull(timingProfile, "timingProfile");
        if (timingProfile.isBlank()) {
            throw new IllegalArgumentException("timingProfile must not be blank");
        }
        Objects.requireNonNull(rate, "rate");
        Objects.requireNonNull(burst, "burst");
    }
}
