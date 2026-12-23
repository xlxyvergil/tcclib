package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Attached-trail lifetime rule. The oracle decides whether a trail uses a fixed configured time or
 * a fraction of its owning particle's lifetime; when the supplier override is verified true, the
 * fraction wins over configured time (for example the hypothesized .85*life versus time=12 must be
 * measured, not chosen here).
 */
public sealed interface FxTrailLifetime permits FxTrailLifetime.FixedTicks, FxTrailLifetime.FractionOfParticleLife {

    record FixedTicks(FxNumber ticks) implements FxTrailLifetime {
        public FixedTicks {
            Objects.requireNonNull(ticks, "ticks");
        }
    }

    record FractionOfParticleLife(FxNumber fraction, boolean overridesConfiguredTime) implements FxTrailLifetime {
        public FractionOfParticleLife {
            Objects.requireNonNull(fraction, "fraction");
        }
    }
}
