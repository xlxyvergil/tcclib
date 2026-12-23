package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;
import java.util.Optional;

/**
 * Render-state descriptor for an own runtime layer. Texture/shader ids refer only to self-authored
 * assets loaded through the runtime asset provider. All booleans are explicit so no hidden default
 * changes depth, culling, filtering or lighting. Depth test/write are distinct from Bloom.
 *
 * @param profileId optional kernel/renderer-registered profile id for VERSION_PROFILE blend state
 */
public record FxMaterial(FxAssetId texture, FxTextureFilter filter, FxBlendMode blend,
                         boolean depthTest, boolean depthWrite, boolean cullBackFaces, boolean lit,
                         FxDisplayPlane plane, Optional<FxAssetId> shader, String profileId) {

    public FxMaterial {
        Objects.requireNonNull(texture, "texture");
        Objects.requireNonNull(filter, "filter");
        Objects.requireNonNull(blend, "blend");
        Objects.requireNonNull(plane, "plane");
        Objects.requireNonNull(shader, "shader");
        Objects.requireNonNull(profileId, "profileId");
    }
}
