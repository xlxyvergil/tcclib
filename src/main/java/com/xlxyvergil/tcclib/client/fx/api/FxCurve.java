package com.xlxyvergil.tcclib.client.fx.api;

import java.util.List;
import java.util.Objects;

/**
 * Curve data with explicit lower/upper output bounds and one or more cubic Bezier segments.
 * The evaluator maps the normalized curve result into [lower, upper] per the verified oracle;
 * this type deliberately contains no guessed sampling, clamping or inverse-x algorithm.
 *
 * @param lower lower output bound (not a substitute for the segment values)
 * @param upper upper output bound
 * @param segments segment list in curve order, stored immutably
 */
public record FxCurve(float lower, float upper, List<FxCubicSegment> segments) {

    public FxCurve {
        Objects.requireNonNull(segments, "segments");
        segments = List.copyOf(segments);
    }
}
