package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Effect/version Bloom configuration. Real multi-pass offscreen bloom is implemented by fx-render;
 * this profile only carries the control model, named channels and raw oracle-confirmed parameters.
 * HDR intermediates are an implementation choice, not implied by this type. A missing shader or
 * incomplete target must surface as a backend diagnostic, never as a brightened/sprite fake bloom.
 */
public record FxBloomProfile(String profileId, FxBloomControl control, boolean enabled,
                             List<FxBloomChannel> channels, Map<String, FxNumber> parameters) {

    public FxBloomProfile {
        Objects.requireNonNull(profileId, "profileId");
        Objects.requireNonNull(control, "control");
        Objects.requireNonNull(channels, "channels");
        Objects.requireNonNull(parameters, "parameters");
        channels = List.copyOf(channels);
        parameters = Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }
}
