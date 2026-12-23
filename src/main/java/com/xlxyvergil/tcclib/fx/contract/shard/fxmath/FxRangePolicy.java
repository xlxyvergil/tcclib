package com.xlxyvergil.tcclib.fx.contract.shard.fxmath;

/**
 * Exact numeric policies observed for authored random ranges in the runtime implementations. These are
 * selected from the explicit {@code FxNumber.RandomRange.legacyIsDecimals} bit by
 * {@link FxMath#rangePolicyFor}; there is no implicit default decimal policy for legacy. The
 * enum is a math-side result/diagnostic policy, while the API carrier itself depends only on
 * {@code java.util.Optional<Boolean>}.
 */
public enum FxRangePolicy {
    /** The 1.20.1 profile {@code RandomConstant(a,b,true)}: float lo + u*(hi-lo), endpoints inclusive for continuous u in [0,1). */
    LEGACY_FLOAT_DECIMALS(FxMathProfile.LEGACY_1_20_1),
    /** The 1.20.1 profile {@code RandomConstant(a,b,false)}: (int)(lo + u*(hi+1-lo)), returned as Float; integer endpoints inclusive for u in [0,1). */
    LEGACY_INTEGER_TRUNCATED(FxMathProfile.LEGACY_1_20_1),
    /** The 1.21.1 profile {@code RandomConstant(a,b)}: Double lo + u*(hi-lo) using double arithmetic; no integer truncation. */
    MODERN_DOUBLE(FxMathProfile.MODERN_1_21_1);

    private final FxMathProfile profile;

    FxRangePolicy(FxMathProfile profile) {
        this.profile = profile;
    }

    public FxMathProfile profile() {
        return profile;
    }
}
