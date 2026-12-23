package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;
import java.util.Optional;

/**
 * Raw numeric input to an emitter module. Evaluation is implemented by fx-math/fx-kernel from the
 * actual jar oracle: uniform range inclusivity, curve sampling, random-curve selection, rounding
 * and unit conversion are NOT defined here. RandomRange/RandomCurve are sampled once per their
 * owning binding, never once per render frame.
 */
public sealed interface FxNumber
        permits FxNumber.Constant, FxNumber.RandomRange, FxNumber.CurveValue, FxNumber.RandomCurve {

    record Constant(float value) implements FxNumber {
    }

    /**
     * Raw authored range plus the explicit legacy random-kind bit. No policy is inferred from the
     * bounds and there is deliberately no silent two-argument constructor.
     *
     * <p>{@code legacyIsDecimals}: in the Photon 1.20.1 format every authored RandomConstant has
     * this boolean. {@code Optional.of(Boolean.TRUE)} is a decimal draw (lo + u*(hi-lo), Float);
     * {@code Optional.of(Boolean.FALSE)} is an integer draw ((int)(lo + u*(hi+1-lo)), returned as
     * Integer/Float). Legacy evaluation MUST fail fast if this field is empty; it must never fall
     * back to a decimal policy. In the Photon 2.2.12+ / 1.21.1 format the field does not exist
     * and {@code Optional.empty()} is the normal value: RandomConstant returns a continuous Double
     * using double arithmetic even when authored bounds were integral. A non-empty flag on the
     * modern profile is not part of that format and must be rejected explicitly rather than
     * silently ignored. {@code FxMath.evalNumber} returns float (same narrowing as Photon's
     * getFloat); {@code FxMath.evalRandomRangeDouble} exposes the raw double precision result.
     * The supplied random coefficient u is expected in [0,1) as returned by nextFloat(); the
     * sample methods do not draw randomness themselves.</p>
     */
    record RandomRange(float min, float max, Optional<Boolean> legacyIsDecimals) implements FxNumber {
        public RandomRange {
            Objects.requireNonNull(legacyIsDecimals, "legacyIsDecimals");
        }
    }

    /** Value is the mapped result of the whole curve, including its lower/upper bounds. */
    record CurveValue(FxCurve curve) implements FxNumber {
        public CurveValue {
            Objects.requireNonNull(curve, "curve");
        }
    }

    /** Stable random selection between two complete curves. */
    record RandomCurve(FxCurve first, FxCurve second) implements FxNumber {
        public RandomCurve {
            Objects.requireNonNull(first, "first");
            Objects.requireNonNull(second, "second");
        }
    }
}
