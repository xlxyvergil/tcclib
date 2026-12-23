package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Named global post-process channel. {@code parameters} carries only values established by the
 * per-version profile (threshold, exposure, radius, weights, formats, pass order, etc.); no numeric
 * key or default is fabricated by the API contract.
 */
public record FxBloomChannel(String id, boolean enabled, FxColor tint, Map<String, FxNumber> parameters) {

    public FxBloomChannel {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("bloom channel id must not be blank");
        }
        Objects.requireNonNull(tint, "tint");
        Objects.requireNonNull(parameters, "parameters");
        parameters = Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }
}
