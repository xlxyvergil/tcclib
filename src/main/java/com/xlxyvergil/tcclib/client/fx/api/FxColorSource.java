package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Raw RGBA color input. A final particle color is produced by the kernel from birth and lifetime
 * sources exactly as the profile specifies (possibly channel-wise multiplication); this interface
 * only carries data and never pre-multiplies or resamples randomness during rendering.
 */
public sealed interface FxColorSource
        permits FxColorSource.Solid, FxColorSource.Gradient, FxColorSource.RandomBetween, FxColorSource.Mix {

    record Solid(FxColor color) implements FxColorSource {
        public Solid {
            Objects.requireNonNull(color, "color");
        }
    }

    record Gradient(FxColorGradient gradient) implements FxColorSource {
        public Gradient {
            Objects.requireNonNull(gradient, "gradient");
        }
    }

    /**
     * One stable random choice between two sources. {@code binding} pins whether the choice is
     * shared by the instance/emitter or independently sampled per particle.
     */
    record RandomBetween(FxColorSource first, FxColorSource second, FxRandomBinding binding, long salt)
            implements FxColorSource {
        public RandomBetween {
            Objects.requireNonNull(first, "first");
            Objects.requireNonNull(second, "second");
            Objects.requireNonNull(binding, "binding");
        }
    }

    /** Mixes two sources by a raw factor (which may itself carry a stable random/curve input). */
    record Mix(FxColorSource first, FxColorSource second, FxNumber factor, FxRandomBinding binding)
            implements FxColorSource {
        public Mix {
            Objects.requireNonNull(first, "first");
            Objects.requireNonNull(second, "second");
            Objects.requireNonNull(factor, "factor");
            Objects.requireNonNull(binding, "binding");
        }
    }
}
