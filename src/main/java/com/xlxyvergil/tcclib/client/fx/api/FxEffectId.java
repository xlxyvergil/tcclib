package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Stable identifier of an immutable effect definition, written as {@code namespace:path}.
 */
public record FxEffectId(String namespace, String path) {

    public FxEffectId {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        if (namespace.isBlank() || path.isBlank()) {
            throw new IllegalArgumentException("effect namespace/path must not be blank");
        }
    }

    public static FxEffectId parse(String value) {
        Objects.requireNonNull(value, "value");
        int colon = value.indexOf(':');
        if (colon <= 0 || colon == value.length() - 1 || value.indexOf(':', colon + 1) >= 0) {
            throw new IllegalArgumentException("expected namespace:path, got " + value);
        }
        return new FxEffectId(value.substring(0, colon), value.substring(colon + 1));
    }

    @Override
    public String toString() {
        return namespace + ":" + path;
    }
}
