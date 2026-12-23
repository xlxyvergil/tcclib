package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Pure value identity of one loaded world instance. The integration layer allocates a fresh,
 * monotonically unique {@code incarnation} whenever a Level is created/replaced (including
 * dimension changes), so a stale table from a previous world can never alias a new one.
 */
public record FxWorldId(String dimension, long incarnation) {

    public FxWorldId {
        Objects.requireNonNull(dimension, "dimension");
        if (dimension.isBlank()) throw new IllegalArgumentException("dimension must not be blank");
    }
}
