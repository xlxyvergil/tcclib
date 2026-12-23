package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Raw cubic Bezier segment: start point, two control handles and end point.
 * The x values are normalized by the evaluator according to the active runtime profile; vertical
 * handles and multi-segment boundaries are intentionally not pre-simplified here.
 */
public record FxCubicSegment(FxVec2 start, FxVec2 control0, FxVec2 control1, FxVec2 end) {

    public FxCubicSegment {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(control0, "control0");
        Objects.requireNonNull(control1, "control1");
        Objects.requireNonNull(end, "end");
    }
}
