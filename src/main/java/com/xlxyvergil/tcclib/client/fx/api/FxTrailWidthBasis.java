package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Meaning of a trail width value, kept explicit so half-width, full-width and a particle-size
 * factor are never silently interchanged. VERSION_PROFILE defers to the runtime profile.
 */
public enum FxTrailWidthBasis {
    WORLD_HALF_WIDTH,
    WORLD_FULL_WIDTH,
    PARTICLE_SIZE_FACTOR,
    VERSION_PROFILE
}
