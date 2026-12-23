package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Per-layer Bloom declaration. Under PER_EMITTER, enabled/tint are applied to this layer only
 * (dark pillars can opt out). Under GLOBAL_POST, the runtime profile decides how a layer feeds
 * the global channel; tint remains raw data and is not silently promoted to a global switch.
 */
public record FxBloomBinding(boolean enabled, FxColor tint, String channelId) {

    public FxBloomBinding {
        Objects.requireNonNull(tint, "tint");
        Objects.requireNonNull(channelId, "channelId");
    }
}
