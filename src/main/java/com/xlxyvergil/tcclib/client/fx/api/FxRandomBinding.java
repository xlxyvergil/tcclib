package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Lifetime/ownership of a random decision. A decision bound to a particle or emitter must be
 * sampled once for that owner and reused across ticks and render frames (no per-frame resampling).
 */
public enum FxRandomBinding {
    /** One stable decision per effect instance. */
    INSTANCE,
    /** One stable decision per emitter component. */
    EMITTER,
    /** One stable decision per spawned particle. */
    PARTICLE
}
