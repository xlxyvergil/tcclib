package com.xlxyvergil.tcclib.client.fx.api;

import java.util.List;
import java.util.Objects;

/**
 * Immutable render-time view of ONE authored beam between its interpolated source/destination
 * anchors. Geometry is a camera-facing ribbon from S to E (stable fallback basis when D and view
 * direction are near collinear). The optional corner list describes the ribbon vertices of this
 * same beam (width/color/uv/phase at each vertex); separate sources are separate FxBeamView
 * entries keyed by their own emitterId. No phase formula is duplicated here.
 */
public record FxBeamView(FxInstanceId instanceId, String emitterId, FxVec3 source, FxVec3 destination,
                         List<FxBeamCornerView> corners, FxBeamKind kind, FxMaterial material,
                         FxBloomBinding bloom) {

    public FxBeamView {
        Objects.requireNonNull(instanceId, "instanceId");
        Objects.requireNonNull(emitterId, "emitterId");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(corners, "corners");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(bloom, "bloom");
        corners = List.copyOf(corners);
    }
}
