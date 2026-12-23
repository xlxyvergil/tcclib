package com.xlxyvergil.tcclib.fx.contract.shard.fxmath;

/**
 * Numeric behaviour profile of the original runtime for one Minecraft line. The implementation
 * source is shared between the two TCCLib projects, but the profiles deliberately do NOT force the
 * same numbers on both versions.
 *
 * <p>{@link #LEGACY_1_20_1}: Photon 1.x / LDLib (Forge 1.20.1). Curves treat the normalized local
 * x as the Bezier parameter, vertical handles are step-like even when the handle y equals the
 * endpoint y, random ranges distinguish integer/decimal draws, random curves always use the
 * min/mean envelope form.
 *
 * <p>{@link #MODERN_1_21_1}: Photon 2.2.12 / LDLib2 (NeoForge 1.21.1). Curves invert the Bezier
 * x polynomial to recover the parameter, equal-y vertical handles are not steps, random ranges
 * are continuous doubles, random curves default to the non-envelope lerp. Only the default
 * {@code Blend} gradient mode (and default {@code Clamp} curve wraps) are represented by fx.api
 * and implemented here; the authored/archived resources use those defaults.</p>
 */
public enum FxMathProfile {
    LEGACY_1_20_1,
    MODERN_1_21_1
}
