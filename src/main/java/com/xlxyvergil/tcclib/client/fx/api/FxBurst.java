package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Burst descriptor. {@code count} is raw (RandomRange is sampled once per wave as the active profile shows).
 * {@code cycles} is carried verbatim: in existing workbench definitions 0 denotes unbounded cycles,
 * not zero repetitions; interval/start-delay/last-cycle boundary behavior is profile-defined.
 */
public record FxBurst(FxNumber count, FxNumber intervalTicks, int cycles, int startDelayTicks) {

    public FxBurst {
        Objects.requireNonNull(count, "count");
        Objects.requireNonNull(intervalTicks, "intervalTicks");
    }
}
