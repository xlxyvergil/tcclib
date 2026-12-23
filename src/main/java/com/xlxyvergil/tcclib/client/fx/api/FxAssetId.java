package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Identifier of an OWN, self-authored runtime asset (texture or GLSL program part).
 * It is never a path into an external effects runtime; the asset provider decides the physical layout.
 */
public record FxAssetId(String namespace, String path) {

    public FxAssetId {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        if (namespace.isBlank() || path.isBlank()) {
            throw new IllegalArgumentException("asset namespace/path must not be blank");
        }
    }
}
