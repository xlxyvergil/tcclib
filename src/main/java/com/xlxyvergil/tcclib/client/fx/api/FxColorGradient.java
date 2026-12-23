package com.xlxyvergil.tcclib.client.fx.api;

import java.util.List;
import java.util.Objects;

/**
 * Raw RGBA gradient with independent RGB and alpha control planes, matching the source
 * GradientColor model. RGB stops and alpha stops may have completely different positions (for
 * example the project's rainbow uses RGB at 0/.25/.5/.75/1 while alpha is authored at 0/.1/.85/1).
 * A single RGBA-stop list cannot represent that without inventing merged stops, so the two planes
 * are explicit here.
 *
 * <p>The lists preserve the exact exported points, order and duplicate positions. This type does
 * NOT insert default white endpoints, sort, deduplicate, quantize or interpolate; those semantics
 * (including endpoint and interpolation quantization/rounding) belong to the oracle-calibrated
 * evaluator. An empty plane means "not exported/resolved", not implicitly white/opaque. Values
 * live in raw floats (FxRgbStop/FxAlphaStop), so premultiplied or 8-bit-quantized source values can
 * be retained without an early conversion changing the bits.
 */
public record FxColorGradient(List<FxRgbStop> rgbStops, List<FxAlphaStop> alphaStops) {

    public FxColorGradient {
        Objects.requireNonNull(rgbStops, "rgbStops");
        Objects.requireNonNull(alphaStops, "alphaStops");
        rgbStops = List.copyOf(rgbStops);
        alphaStops = List.copyOf(alphaStops);
    }
}
