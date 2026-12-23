package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Render state at one vertex/strip corner of a SINGLE authored beam. Width/color/uv/phase are
 * already evaluated for this vertex; the renderer must preserve them. This is not a separate
 * emitter/source: the four workbench beams and twelve rune beams are separate FxBeamSpec
 * components, each producing its own FxBeamView with its own source/destination.
 */
public record FxBeamCornerView(int cornerIndex, float width, FxColor color, FxVec2 uvOffset,
                               float phaseTicks) {

    public FxBeamCornerView {
        Objects.requireNonNull(color, "color");
        Objects.requireNonNull(uvOffset, "uvOffset");
    }
}
